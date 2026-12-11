package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ApexVaultContainer
import com.example.core.crypto.BackupVerificationResult
import com.example.core.crypto.PassphraseGenerationConfig
import com.example.core.crypto.PasswordGenerationConfig
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.crypto.TokenFormat
import com.example.core.crypto.TotpHotpEngine
import com.example.core.database.VaultConfigEntity
import com.example.core.datastore.VaultPreferences
import com.example.core.model.AppThemePreset
import com.example.core.model.AuditEvent
import com.example.core.model.AuditEventType
import com.example.core.model.AuthenticatorAccount
import com.example.core.model.KdfProfile
import com.example.core.model.PasswordHealthReport
import com.example.core.model.PasswordHistoryItem
import com.example.core.model.VaultEntry
import com.example.core.model.VaultFolder
import com.example.core.security.DeviceSecurityReport
import com.example.core.security.VaultSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.crypto.Cipher

enum class VaultFilterMode(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    LOGINS("Logins"),
    DEVELOPER("Developer"),
    NOTES("Notes"),
    CARDS_ID("Cards & ID"),
    TRASH("Trash")
}

class ApexVaultViewModel(application: Application) : AndroidViewModel(application) {
    val container = ApexVaultContainer.get(application)
    private val repository = container.repository
    val sessionManager = container.sessionManager
    val keystoreManager = container.keystoreManager
    val passwordGenerator = container.passwordGenerator
    val clipboardManager = container.clipboardManager

    val sessionState: StateFlow<VaultSessionState> = sessionManager.sessionState
    val entries: StateFlow<List<VaultEntry>> = repository.entries
    val folders: StateFlow<List<VaultFolder>> = repository.folders
    val authenticators: StateFlow<List<AuthenticatorAccount>> = repository.authenticators
    val auditEvents: StateFlow<List<AuditEvent>> = repository.auditEvents
    val clipboardBanner: StateFlow<String?> = clipboardManager.statusBanner

    val preferences: StateFlow<VaultPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = VaultPreferences()
        )

    private val _vaultConfig = MutableStateFlow<VaultConfigEntity?>(null)
    val vaultConfig: StateFlow<VaultConfigEntity?> = _vaultConfig.asStateFlow()

    private val _diagnostics = MutableStateFlow(container.diagnostics.inspect())
    val diagnostics: StateFlow<DeviceSecurityReport> = _diagnostics.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterMode = MutableStateFlow(VaultFilterMode.ALL)
    val filterMode: StateFlow<VaultFilterMode> = _filterMode.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedEntryHistory = MutableStateFlow<List<PasswordHistoryItem>>(emptyList())
    val selectedEntryHistory: StateFlow<List<PasswordHistoryItem>> = _selectedEntryHistory.asStateFlow()

    private val _lastBackupVerification = MutableStateFlow<BackupVerificationResult?>(null)
    val lastBackupVerification: StateFlow<BackupVerificationResult?> = _lastBackupVerification.asStateFlow()

    val filteredEntries: StateFlow<List<VaultEntry>> = combine(
        entries,
        searchQuery,
        filterMode,
        selectedFolderId
    ) { all, query, filter, folderId ->
        val q = query.trim().lowercase()
        all.filter { entry ->
            val modeMatches = when (filter) {
                VaultFilterMode.TRASH -> entry.isTrashed
                VaultFilterMode.ALL -> !entry.isTrashed
                VaultFilterMode.FAVORITES -> !entry.isTrashed && entry.isFavorite
                VaultFilterMode.LOGINS -> !entry.isTrashed && (
                    entry.type.name.contains("LOGIN") || entry.type.name == "EMAIL_ACCOUNT"
                )
                VaultFilterMode.DEVELOPER -> !entry.isTrashed && entry.type.isDeveloperType
                VaultFilterMode.NOTES -> !entry.isTrashed && (
                    entry.type.name == "SECURE_NOTE" || entry.type.name == "RECOVERY_CODES"
                )
                VaultFilterMode.CARDS_ID -> !entry.isTrashed && (
                    entry.type.name == "PAYMENT_CARD" || entry.type.name == "IDENTITY_DOCUMENT"
                )
            }
            val folderMatches = folderId == null || entry.folderId == folderId
            // Never index raw password values in search!
            val queryMatches = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.username.lowercase().contains(q) ||
                entry.email.lowercase().contains(q) ||
                entry.url.lowercase().contains(q) ||
                entry.host.lowercase().contains(q) ||
                entry.project.lowercase().contains(q) ||
                entry.notes.lowercase().contains(q) ||
                entry.tags.any { it.lowercase().contains(q) } ||
                entry.type.displayName.lowercase().contains(q)
            modeMatches && folderMatches && queryMatches
        }.sortedWith(
            compareByDescending<VaultEntry> { it.isFavorite }
                .thenByDescending { it.updatedAtMillis }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val passwordHealth: StateFlow<PasswordHealthReport> = entries
        .combine(sessionState) { list, state ->
            if (state is VaultSessionState.Unlocked) {
                PasswordStrengthAnalyzer.analyzeVaultHealth(list)
            } else {
                PasswordHealthReport(0, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            PasswordHealthReport(0, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        )

    init {
        viewModelScope.launch {
            sessionManager.loadInitialState()
            refreshMetadata()
        }
    }

    fun refreshDiagnostics() {
        _diagnostics.value = container.diagnostics.inspect()
        viewModelScope.launch { refreshMetadata() }
    }

    private suspend fun refreshMetadata() {
        _vaultConfig.value = sessionManager.getVaultConfig()
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun setSearchQuery(query: String) {
        sessionManager.recordUserActivity()
        _searchQuery.value = query
    }

    fun setFilterMode(mode: VaultFilterMode) {
        sessionManager.recordUserActivity()
        _filterMode.value = mode
        if (mode == VaultFilterMode.TRASH) {
            _selectedFolderId.value = null
        }
    }

    fun setSelectedFolder(folderId: String?) {
        sessionManager.recordUserActivity()
        _selectedFolderId.value = folderId
    }

    fun createVault(masterPassword: String, profile: KdfProfile, hint: String?) {
        viewModelScope.launch {
            _authError.value = null
            val result = sessionManager.createNewVault(
                masterPassword = masterPassword.toCharArray(),
                kdfProfile = profile,
                passwordHint = hint
            )
            result.onSuccess {
                repository.logAuditEvent(
                    AuditEventType.VAULT_CREATED,
                    "Initialized encrypted vault (${profile.displayName} Argon2id)"
                )
                repository.refreshUnlockedVault()
                refreshMetadata()
                refreshDiagnostics()
            }.onFailure { err ->
                _authError.value = err.message ?: "Failed to initialize vault"
            }
        }
    }

    fun unlockWithMasterPassword(password: String) {
        viewModelScope.launch {
            _authError.value = null
            val result = sessionManager.unlockWithMasterPassword(password.toCharArray())
            result.onSuccess {
                repository.logAuditEvent(AuditEventType.VAULT_UNLOCKED, "Unlocked via master password")
                repository.refreshUnlockedVault()
                refreshMetadata()
                refreshDiagnostics()
            }.onFailure { err ->
                _authError.value = err.message ?: "Incorrect master password"
                refreshMetadata()
            }
        }
    }

    fun unlockWithBiometricCipher(cipher: Cipher) {
        viewModelScope.launch {
            _authError.value = null
            val result = sessionManager.unlockWithBiometricCipher(cipher)
            result.onSuccess {
                repository.logAuditEvent(AuditEventType.VAULT_UNLOCKED, "Unlocked via hardware-backed biometrics")
                repository.refreshUnlockedVault()
                refreshMetadata()
                refreshDiagnostics()
            }.onFailure { err ->
                _authError.value = err.message ?: "Biometric unlock failed"
                refreshMetadata()
            }
        }
    }

    fun completeBiometricEnrollment(cipher: Cipher) {
        viewModelScope.launch {
            val result = sessionManager.completeBiometricEnrollment(cipher)
            result.onSuccess {
                repository.logAuditEvent(AuditEventType.BIOMETRIC_ENABLED, "Hardware-backed biometric unlock enabled")
                refreshMetadata()
                refreshDiagnostics()
                _toastMessage.value = "Biometric unlock enabled"
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "Could not enable biometrics"
            }
        }
    }

    fun disableBiometricUnlock() {
        viewModelScope.launch {
            sessionManager.disableBiometricUnlock()
            repository.logAuditEvent(AuditEventType.BIOMETRIC_DISABLED, "Biometric unlock disabled")
            refreshMetadata()
            refreshDiagnostics()
            _toastMessage.value = "Biometric unlock disabled"
        }
    }

    fun lockVault() {
        viewModelScope.launch {
            if (sessionState.value is VaultSessionState.Unlocked) {
                repository.logAuditEvent(AuditEventType.VAULT_LOCKED, "Vault locked")
            }
            clipboardManager.clearIfOwned()
            _searchQuery.value = ""
            _selectedEntryHistory.value = emptyList()
            sessionManager.lockVault()
            refreshMetadata()
        }
    }

    fun onAppBackgrounded() {
        sessionManager.markAppBackgrounded()
        val prefs = preferences.value
        if (prefs.lockOnBackground && prefs.autoLockTimeoutSeconds == 0) {
            lockVault()
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val prefs = preferences.value
            sessionManager.evaluateAutoLockOnResume(
                timeoutSeconds = prefs.autoLockTimeoutSeconds,
                lockOnBackground = prefs.lockOnBackground
            )
            refreshDiagnostics()
        }
    }

    fun saveEntry(entry: VaultEntry) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.saveEntry(entry)
            _toastMessage.value = "Saved '${entry.title}'"
        }
    }

    fun toggleFavorite(entryId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch { repository.toggleFavorite(entryId) }
    }

    fun moveToTrash(entryId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.moveToTrash(entryId)
            _toastMessage.value = "Moved to encrypted trash"
        }
    }

    fun restoreFromTrash(entryId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.restoreFromTrash(entryId)
            _toastMessage.value = "Restored from trash"
        }
    }

    fun permanentlyDeleteEntry(entryId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.permanentlyDeleteEntry(entryId)
            _toastMessage.value = "Entry permanently deleted"
        }
    }

    fun emptyTrash() {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.emptyTrash()
            _toastMessage.value = "Trash emptied"
        }
    }

    fun loadPasswordHistory(entryId: String) {
        viewModelScope.launch {
            _selectedEntryHistory.value = repository.getPasswordHistory(entryId)
        }
    }

    fun saveFolder(name: String, colorHex: String = "#00D9FF") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.saveFolder(VaultFolder(name = clean, colorHex = colorHex))
            _toastMessage.value = "Folder '$clean' created"
        }
    }

    fun deleteFolder(folderId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
            repository.deleteFolderPreservingEntries(folderId)
            _toastMessage.value = "Folder deleted (entries preserved)"
        }
    }

    fun saveAuthenticator(account: AuthenticatorAccount, onResult: (Result<Unit>) -> Unit = {}) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            val res = runCatching {
                repository.saveAuthenticator(account)
            }
            res.onSuccess {
                _toastMessage.value = "Saved 2FA account: ${account.issuer}"
            }
            onResult(res)
        }
    }

    fun importOtpAuthUri(rawUri: String, onResult: (Result<AuthenticatorAccount>) -> Unit) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            val parsed = runCatching { TotpHotpEngine.parseOtpAuthUri(rawUri) }
            parsed.onSuccess { account ->
                repository.saveAuthenticator(account)
                _toastMessage.value = "Imported ${account.issuer} (${account.type.name})"
            }
            onResult(parsed)
        }
    }

    fun incrementHotp(accountId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.incrementHotpCounter(accountId)
            _toastMessage.value = "Generated next HOTP code"
        }
    }

    fun toggleAuthenticatorFavorite(accountId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch { repository.toggleAuthenticatorFavorite(accountId) }
    }

    fun deleteAuthenticator(accountId: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            repository.deleteAuthenticator(accountId)
            _toastMessage.value = "Authenticator account removed"
        }
    }

    fun copySecret(label: String, value: String, logAudit: Boolean = true) {
        sessionManager.recordUserActivity()
        clipboardManager.copySensitive(
            label = label,
            value = value,
            timeoutSeconds = preferences.value.clipboardTimeoutSeconds
        )
        if (logAudit) {
            viewModelScope.launch {
                repository.logAuditEvent(AuditEventType.SECRET_COPIED, "Copied $label to sensitive clipboard")
            }
        }
    }

    fun changeMasterPassword(
        currentPassword: String,
        newPassword: String,
        profile: KdfProfile,
        hint: String?,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = sessionManager.changeMasterPassword(
                currentPassword = currentPassword.toCharArray(),
                newPassword = newPassword.toCharArray(),
                newProfile = profile,
                newHint = hint
            )
            res.onSuccess {
                repository.logAuditEvent(
                    AuditEventType.MASTER_PASSWORD_CHANGED,
                    "Rewrapped Vault Encryption Key with fresh Argon2id salt (${profile.displayName})"
                )
                refreshMetadata()
                _toastMessage.value = "Master password updated"
            }
            onComplete(res)
        }
    }

    fun createBackupContainer(
        backupPassword: String,
        profile: KdfProfile,
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.exportEncryptedBackup(backupPassword.toCharArray(), profile)
            res.onSuccess { refreshMetadata() }
            onComplete(res)
        }
    }

    fun verifyBackup(rawContainer: String, backupPassword: String) {
        viewModelScope.launch {
            val res = repository.verifyBackupContainer(rawContainer, backupPassword.toCharArray())
            _lastBackupVerification.value = res
            refreshMetadata()
            _toastMessage.value = if (res.valid) "Backup verified successfully" else res.message
        }
    }

    fun restoreBackup(
        rawContainer: String,
        backupPassword: String,
        replaceExisting: Boolean,
        onComplete: (Result<Int>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.restoreFromBackup(
                rawContainer = rawContainer,
                backupPassword = backupPassword.toCharArray(),
                replaceExisting = replaceExisting
            )
            val mapped = res.map { it.entries.size + it.authenticators.size }
            mapped.onSuccess { count ->
                _toastMessage.value = "Restored $count encrypted records"
            }
            onComplete(mapped)
        }
    }

    fun generatePassword(config: PasswordGenerationConfig): String =
        passwordGenerator.generatePassword(config)

    fun generatePassphrase(config: PassphraseGenerationConfig): String =
        passwordGenerator.generatePassphrase(config)

    fun generateToken(format: TokenFormat): String =
        passwordGenerator.generateToken(format)

    // Preference setters
    fun setThemePreset(preset: AppThemePreset) = viewModelScope.launch {
        container.preferencesRepository.setThemePreset(preset)
    }

    fun setAutoLockTimeout(seconds: Int) = viewModelScope.launch {
        container.preferencesRepository.setAutoLockTimeoutSeconds(seconds)
    }

    fun setLockOnBackground(enabled: Boolean) = viewModelScope.launch {
        container.preferencesRepository.setLockOnBackground(enabled)
    }

    fun setClipboardTimeout(seconds: Int) = viewModelScope.launch {
        container.preferencesRepository.setClipboardTimeoutSeconds(seconds)
    }

    fun setScreenPrivacy(enabled: Boolean) = viewModelScope.launch {
        container.preferencesRepository.setScreenPrivacyEnabled(enabled)
    }

    fun setHideOtpUntilTap(enabled: Boolean) = viewModelScope.launch {
        container.preferencesRepository.setHideOtpUntilTap(enabled)
    }

    fun setCompactAuthenticatorLayout(enabled: Boolean) = viewModelScope.launch {
        container.preferencesRepository.setCompactAuthenticatorLayout(enabled)
    }
}
