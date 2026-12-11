package com.example.core.security

import com.example.core.crypto.BackupManifest
import com.example.core.crypto.BackupVerificationResult
import com.example.core.crypto.EncryptedPayload
import com.example.core.crypto.KdfConfig
import com.example.core.crypto.TotpHotpEngine
import com.example.core.crypto.VaultBackupEngine
import com.example.core.crypto.VaultCryptoEngine
import com.example.core.database.ApexVaultDatabase
import com.example.core.database.EncryptedAuditEventEntity
import com.example.core.database.EncryptedEntryEntity
import com.example.core.database.EncryptedFolderEntity
import com.example.core.database.EncryptedPasswordHistoryEntity
import com.example.core.database.EncryptedTotpEntity
import com.example.core.model.AuditEvent
import com.example.core.model.AuditEventType
import com.example.core.model.AuthenticatorAccount
import com.example.core.model.KdfProfile
import com.example.core.model.OtpType
import com.example.core.model.PasswordHistoryItem
import com.example.core.model.VaultEntry
import com.example.core.model.VaultFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Encrypted Repository mediating between Room ciphertext tables and volatile in-memory
 * decrypted state. Plaintext collections are automatically cleared whenever the vault locks.
 */
class VaultRepository(
    private val database: ApexVaultDatabase,
    val sessionManager: VaultSessionManager,
    private val cryptoEngine: VaultCryptoEngine = VaultCryptoEngine(),
    private val backupEngine: VaultBackupEngine = VaultBackupEngine(cryptoEngine)
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _entries = MutableStateFlow<List<VaultEntry>>(emptyList())
    val entries: StateFlow<List<VaultEntry>> = _entries.asStateFlow()

    private val _folders = MutableStateFlow<List<VaultFolder>>(emptyList())
    val folders: StateFlow<List<VaultFolder>> = _folders.asStateFlow()

    private val _authenticators = MutableStateFlow<List<AuthenticatorAccount>>(emptyList())
    val authenticators: StateFlow<List<AuthenticatorAccount>> = _authenticators.asStateFlow()

    private val _auditEvents = MutableStateFlow<List<AuditEvent>>(emptyList())
    val auditEvents: StateFlow<List<AuditEvent>> = _auditEvents.asStateFlow()

    init {
        sessionManager.setOnVaultLockedListener {
            clearDecryptedCaches()
        }
    }

    fun clearDecryptedCaches() {
        _entries.value = emptyList()
        _folders.value = emptyList()
        _authenticators.value = emptyList()
        _auditEvents.value = emptyList()
    }

    suspend fun refreshUnlockedVault() = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: run {
            clearDecryptedCaches()
            return@withContext
        }

        val decryptedEntries = database.entryDao().getAllForVault(keys.vaultId).mapNotNull { row ->
            runCatching {
                val payload = EncryptedPayload(
                    nonce = row.nonce,
                    ciphertext = row.ciphertext,
                    keyVersion = row.keyVersion,
                    formatVersion = row.formatVersion
                )
                val plainJson = cryptoEngine.decryptRecord(
                    payload = payload,
                    subkey = keys.recordKey,
                    vaultId = row.vaultId,
                    recordId = row.id,
                    recordType = RECORD_TYPE_ENTRY
                )
                json.decodeFromString<VaultEntry>(plainJson)
            }.getOrNull()
        }

        val decryptedFolders = database.folderDao().getAllForVault(keys.vaultId).mapNotNull { row ->
            runCatching {
                val payload = EncryptedPayload(
                    nonce = row.nonce,
                    ciphertext = row.ciphertext,
                    keyVersion = row.keyVersion,
                    formatVersion = row.formatVersion
                )
                val plainJson = cryptoEngine.decryptRecord(
                    payload = payload,
                    subkey = keys.folderKey,
                    vaultId = row.vaultId,
                    recordId = row.id,
                    recordType = RECORD_TYPE_FOLDER
                )
                json.decodeFromString<VaultFolder>(plainJson)
            }.getOrNull()
        }

        val decryptedTotp = database.totpDao().getAllForVault(keys.vaultId).mapNotNull { row ->
            runCatching {
                val payload = EncryptedPayload(
                    nonce = row.nonce,
                    ciphertext = row.ciphertext,
                    keyVersion = row.keyVersion,
                    formatVersion = row.formatVersion
                )
                val plainJson = cryptoEngine.decryptRecord(
                    payload = payload,
                    subkey = keys.totpKey,
                    vaultId = row.vaultId,
                    recordId = row.id,
                    recordType = RECORD_TYPE_TOTP
                )
                json.decodeFromString<AuthenticatorAccount>(plainJson)
            }.getOrNull()
        }

        val decryptedAudit = database.auditDao().getRecentForVault(keys.vaultId).mapNotNull { row ->
            runCatching {
                val payload = EncryptedPayload(
                    nonce = row.nonce,
                    ciphertext = row.ciphertext,
                    keyVersion = row.keyVersion,
                    formatVersion = row.formatVersion
                )
                val plainJson = cryptoEngine.decryptRecord(
                    payload = payload,
                    subkey = keys.auditKey,
                    vaultId = row.vaultId,
                    recordId = row.id,
                    recordType = RECORD_TYPE_AUDIT
                )
                json.decodeFromString<AuditEvent>(plainJson)
            }.getOrNull()
        }

        _entries.value = decryptedEntries
        _folders.value = decryptedFolders
        _authenticators.value = decryptedTotp
        _auditEvents.value = decryptedAudit
    }

    suspend fun saveEntry(entry: VaultEntry, recordHistoryIfChanged: Boolean = true) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        val existing = _entries.value.firstOrNull { it.id == entry.id }
        val updated = entry.copy(
            vaultId = keys.vaultId,
            updatedAtMillis = System.currentTimeMillis()
        )

        if (recordHistoryIfChanged && existing != null &&
            existing.secret.isNotBlank() && existing.secret != updated.secret
        ) {
            savePasswordHistoryItem(
                PasswordHistoryItem(
                    entryId = updated.id,
                    previousSecret = existing.secret,
                    reason = "Replaced on edit"
                ),
                keys
            )
        }

        val entity = encryptEntry(updated, keys)
        database.entryDao().upsert(entity)
        logAuditEvent(
            type = if (existing == null) AuditEventType.ENTRY_CREATED else AuditEventType.ENTRY_UPDATED,
            summary = "${updated.type.displayName}: ${updated.title}"
        )
        refreshUnlockedVault()
    }

    suspend fun toggleFavorite(entryId: String) = withContext(Dispatchers.IO) {
        val current = _entries.value.firstOrNull { it.id == entryId } ?: return@withContext
        saveEntry(current.copy(isFavorite = !current.isFavorite), recordHistoryIfChanged = false)
    }

    suspend fun moveToTrash(entryId: String) = withContext(Dispatchers.IO) {
        val current = _entries.value.firstOrNull { it.id == entryId } ?: return@withContext
        saveEntry(
            current.copy(isTrashed = true, trashedAtMillis = System.currentTimeMillis()),
            recordHistoryIfChanged = false
        )
        logAuditEvent(AuditEventType.ENTRY_TRASHED, "Moved '${current.title}' to encrypted trash")
        refreshUnlockedVault()
    }

    suspend fun restoreFromTrash(entryId: String) = withContext(Dispatchers.IO) {
        val current = _entries.value.firstOrNull { it.id == entryId } ?: return@withContext
        saveEntry(
            current.copy(isTrashed = false, trashedAtMillis = null),
            recordHistoryIfChanged = false
        )
        logAuditEvent(AuditEventType.ENTRY_RESTORED, "Restored '${current.title}' from trash")
        refreshUnlockedVault()
    }

    suspend fun permanentlyDeleteEntry(entryId: String) = withContext(Dispatchers.IO) {
        val title = _entries.value.firstOrNull { it.id == entryId }?.title ?: "entry"
        database.entryDao().deleteById(entryId)
        database.passwordHistoryDao().deleteForEntry(entryId)
        logAuditEvent(AuditEventType.ENTRY_DELETED, "Permanently deleted '$title'")
        refreshUnlockedVault()
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        database.entryDao().deleteAllTrashed(keys.vaultId)
        logAuditEvent(AuditEventType.ENTRY_DELETED, "Emptied encrypted trash")
        refreshUnlockedVault()
    }

    suspend fun getPasswordHistory(entryId: String): List<PasswordHistoryItem> = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext emptyList()
        database.passwordHistoryDao().getForEntry(keys.vaultId, entryId).mapNotNull { row ->
            runCatching {
                val plainJson = cryptoEngine.decryptRecord(
                    payload = EncryptedPayload(row.nonce, row.ciphertext, row.keyVersion, row.formatVersion),
                    subkey = keys.historyKey,
                    vaultId = row.vaultId,
                    recordId = row.id,
                    recordType = RECORD_TYPE_HISTORY
                )
                json.decodeFromString<PasswordHistoryItem>(plainJson)
            }.getOrNull()
        }
    }

    suspend fun saveFolder(folder: VaultFolder) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        val normalized = folder.copy(vaultId = keys.vaultId)
        val encrypted = cryptoEngine.encryptRecord(
            plaintextUtf8 = json.encodeToString(normalized),
            subkey = keys.folderKey,
            vaultId = keys.vaultId,
            recordId = normalized.id,
            recordType = RECORD_TYPE_FOLDER,
            keyVersion = keys.keyVersion
        )
        database.folderDao().upsert(
            EncryptedFolderEntity(
                id = normalized.id,
                vaultId = keys.vaultId,
                nonce = encrypted.nonce,
                ciphertext = encrypted.ciphertext,
                keyVersion = encrypted.keyVersion,
                formatVersion = encrypted.formatVersion,
                createdAtMillis = normalized.createdAtMillis
            )
        )
        refreshUnlockedVault()
    }

    /**
     * Deleting a folder unassigns entries back to root without destroying credentials.
     */
    suspend fun deleteFolderPreservingEntries(folderId: String) = withContext(Dispatchers.IO) {
        val affected = _entries.value.filter { it.folderId == folderId }
        for (entry in affected) {
            saveEntry(entry.copy(folderId = null), recordHistoryIfChanged = false)
        }
        database.folderDao().deleteById(folderId)
        refreshUnlockedVault()
    }

    suspend fun saveAuthenticator(account: AuthenticatorAccount) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        // Validate Base32 secret before persisting
        TotpHotpEngine.decodeBase32(account.secretBase32)
        val normalized = account.copy(
            vaultId = keys.vaultId,
            secretBase32 = account.secretBase32.uppercase().replace(" ", "").replace("-", "")
        )
        val entity = encryptTotp(normalized, keys)
        database.totpDao().upsert(entity)
        logAuditEvent(AuditEventType.OTP_ADDED, "Saved ${normalized.type.name} account: ${normalized.issuer}")
        refreshUnlockedVault()
    }

    suspend fun incrementHotpCounter(accountId: String) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        val current = _authenticators.value.firstOrNull { it.id == accountId } ?: return@withContext
        if (current.type != OtpType.HOTP) return@withContext
        val updated = current.copy(counter = current.counter + 1L)
        database.totpDao().upsert(encryptTotp(updated, keys))
        refreshUnlockedVault()
    }

    suspend fun toggleAuthenticatorFavorite(accountId: String) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        val current = _authenticators.value.firstOrNull { it.id == accountId } ?: return@withContext
        database.totpDao().upsert(encryptTotp(current.copy(isFavorite = !current.isFavorite), keys))
        refreshUnlockedVault()
    }

    suspend fun deleteAuthenticator(accountId: String) = withContext(Dispatchers.IO) {
        val issuer = _authenticators.value.firstOrNull { it.id == accountId }?.issuer ?: "account"
        database.totpDao().deleteById(accountId)
        logAuditEvent(AuditEventType.OTP_DELETED, "Removed authenticator account: $issuer")
        refreshUnlockedVault()
    }

    /**
     * Records strictly sanitized audit metadata (NEVER secrets, passwords, or OTP codes).
     */
    suspend fun logAuditEvent(type: AuditEventType, summary: String) = withContext(Dispatchers.IO) {
        val keys = sessionManager.getActiveKeysOrNull() ?: return@withContext
        val event = AuditEvent(type = type, summary = summary)
        val encrypted = cryptoEngine.encryptRecord(
            plaintextUtf8 = json.encodeToString(event),
            subkey = keys.auditKey,
            vaultId = keys.vaultId,
            recordId = event.id,
            recordType = RECORD_TYPE_AUDIT,
            keyVersion = keys.keyVersion
        )
        database.auditDao().insert(
            EncryptedAuditEventEntity(
                id = event.id,
                vaultId = keys.vaultId,
                nonce = encrypted.nonce,
                ciphertext = encrypted.ciphertext,
                keyVersion = encrypted.keyVersion,
                formatVersion = encrypted.formatVersion,
                timestampMillis = event.timestampMillis
            )
        )
        val currentList = _auditEvents.value
        _auditEvents.value = (listOf(event) + currentList).take(200)
    }

    suspend fun exportEncryptedBackup(
        backupPassword: CharArray,
        profile: KdfProfile = KdfProfile.STRONG
    ): Result<String> = withContext(Dispatchers.Default) {
        val keys = sessionManager.getActiveKeysOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Unlock vault before creating a backup"))
        return@withContext try {
            val container = backupEngine.createEncryptedBackup(
                backupPassword = backupPassword,
                entries = _entries.value,
                folders = _folders.value,
                authenticators = _authenticators.value,
                kdfConfig = KdfConfig.fromProfile(profile)
            )
            // Immediately verify the freshly generated container before reporting success
            val verification = backupEngine.verifyBackup(container, backupPassword.copyOf())
            if (!verification.valid) {
                return@withContext Result.failure(IllegalStateException("Backup self-verification failed: ${verification.message}"))
            }
            val now = System.currentTimeMillis()
            database.vaultConfigDao().updateLastBackup(keys.vaultId, now)
            database.vaultConfigDao().updateLastBackupVerified(keys.vaultId, now)
            logAuditEvent(
                AuditEventType.BACKUP_EXPORTED,
                "Created & verified .apexvault backup (${_entries.value.size} entries, ${_authenticators.value.size} 2FA)"
            )
            Result.success(container)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyBackupContainer(
        rawContainer: String,
        backupPassword: CharArray
    ): BackupVerificationResult = withContext(Dispatchers.Default) {
        val result = backupEngine.verifyBackup(rawContainer, backupPassword)
        if (result.valid) {
            sessionManager.getActiveKeysOrNull()?.let { keys ->
                database.vaultConfigDao().updateLastBackupVerified(keys.vaultId, System.currentTimeMillis())
                logAuditEvent(AuditEventType.BACKUP_VERIFIED, result.message)
            }
        }
        result
    }

    /**
     * Merges a verified encrypted backup into the currently unlocked vault without overwriting
     * active entries until decryption and manifest validation have succeeded.
     */
    suspend fun restoreFromBackup(
        rawContainer: String,
        backupPassword: CharArray,
        replaceExisting: Boolean = false
    ): Result<BackupManifest> = withContext(Dispatchers.Default) {
        val keys = sessionManager.getActiveKeysOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Vault must be unlocked to restore"))
        return@withContext try {
            val manifest = backupEngine.decryptAndValidateBackup(rawContainer, backupPassword)
            val encryptedEntries = manifest.entries.map { encryptEntry(it.copy(vaultId = keys.vaultId), keys) }
            val encryptedFolders = manifest.folders.map { folder ->
                val normalized = folder.copy(vaultId = keys.vaultId)
                val enc = cryptoEngine.encryptRecord(
                    plaintextUtf8 = json.encodeToString(normalized),
                    subkey = keys.folderKey,
                    vaultId = keys.vaultId,
                    recordId = normalized.id,
                    recordType = RECORD_TYPE_FOLDER,
                    keyVersion = keys.keyVersion
                )
                EncryptedFolderEntity(
                    id = normalized.id,
                    vaultId = keys.vaultId,
                    nonce = enc.nonce,
                    ciphertext = enc.ciphertext,
                    keyVersion = enc.keyVersion,
                    formatVersion = enc.formatVersion,
                    createdAtMillis = normalized.createdAtMillis
                )
            }
            val encryptedTotp = manifest.authenticators.map { encryptTotp(it.copy(vaultId = keys.vaultId), keys) }

            withContext(Dispatchers.IO) {
                if (replaceExisting) {
                    database.entryDao().deleteAllForVault(keys.vaultId)
                    database.folderDao().deleteAllForVault(keys.vaultId)
                    database.totpDao().deleteAllForVault(keys.vaultId)
                }
                database.folderDao().upsertAll(encryptedFolders)
                database.entryDao().upsertAll(encryptedEntries)
                database.totpDao().upsertAll(encryptedTotp)
            }
            logAuditEvent(
                AuditEventType.BACKUP_RESTORED,
                "Restored ${manifest.entries.size} entries and ${manifest.authenticators.size} 2FA accounts"
            )
            refreshUnlockedVault()
            Result.success(manifest)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun savePasswordHistoryItem(item: PasswordHistoryItem, keys: ActiveVaultKeys) {
        val encrypted = cryptoEngine.encryptRecord(
            plaintextUtf8 = json.encodeToString(item),
            subkey = keys.historyKey,
            vaultId = keys.vaultId,
            recordId = item.id,
            recordType = RECORD_TYPE_HISTORY,
            keyVersion = keys.keyVersion
        )
        database.passwordHistoryDao().insert(
            EncryptedPasswordHistoryEntity(
                id = item.id,
                vaultId = keys.vaultId,
                entryId = item.entryId,
                nonce = encrypted.nonce,
                ciphertext = encrypted.ciphertext,
                keyVersion = encrypted.keyVersion,
                formatVersion = encrypted.formatVersion,
                replacedAtMillis = item.replacedAtMillis
            )
        )
    }

    private fun encryptEntry(entry: VaultEntry, keys: ActiveVaultKeys): EncryptedEntryEntity {
        val enc = cryptoEngine.encryptRecord(
            plaintextUtf8 = json.encodeToString(entry),
            subkey = keys.recordKey,
            vaultId = keys.vaultId,
            recordId = entry.id,
            recordType = RECORD_TYPE_ENTRY,
            keyVersion = keys.keyVersion
        )
        return EncryptedEntryEntity(
            id = entry.id,
            vaultId = keys.vaultId,
            entryType = entry.type.name,
            nonce = enc.nonce,
            ciphertext = enc.ciphertext,
            keyVersion = enc.keyVersion,
            formatVersion = enc.formatVersion,
            isFavorite = entry.isFavorite,
            isTrashed = entry.isTrashed,
            updatedAtMillis = entry.updatedAtMillis
        )
    }

    private fun encryptTotp(account: AuthenticatorAccount, keys: ActiveVaultKeys): EncryptedTotpEntity {
        val enc = cryptoEngine.encryptRecord(
            plaintextUtf8 = json.encodeToString(account),
            subkey = keys.totpKey,
            vaultId = keys.vaultId,
            recordId = account.id,
            recordType = RECORD_TYPE_TOTP,
            keyVersion = keys.keyVersion
        )
        return EncryptedTotpEntity(
            id = account.id,
            vaultId = keys.vaultId,
            nonce = enc.nonce,
            ciphertext = enc.ciphertext,
            keyVersion = enc.keyVersion,
            formatVersion = enc.formatVersion,
            isFavorite = account.isFavorite,
            createdAtMillis = account.createdAtMillis
        )
    }

    companion object {
        private const val RECORD_TYPE_ENTRY = "vault_entry"
        private const val RECORD_TYPE_FOLDER = "vault_folder"
        private const val RECORD_TYPE_TOTP = "totp_account"
        private const val RECORD_TYPE_AUDIT = "audit_event"
        private const val RECORD_TYPE_HISTORY = "password_history"
    }
}
