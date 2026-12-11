package com.example.core.security

import com.example.core.crypto.EncryptedPayload
import com.example.core.crypto.KdfConfig
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.VaultCryptoEngine
import com.example.core.crypto.VaultCryptoException
import com.example.core.crypto.wipe
import com.example.core.database.VaultConfigDao
import com.example.core.database.VaultConfigEntity
import com.example.core.model.KdfProfile
import com.example.core.model.VaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

sealed interface VaultSessionState {
    data object Uninitialized : VaultSessionState
    data class Locked(
        val biometricEnabled: Boolean,
        val passwordHint: String?,
        val failedAttempts: Int,
        val lockoutUntilMillis: Long
    ) : VaultSessionState
    data class Unlocking(val message: String = "Deriving key with Argon2id…") : VaultSessionState
    data class Unlocked(val vaultId: String, val keyVersion: Int) : VaultSessionState
    data object ReauthenticationRequired : VaultSessionState
    data object Locking : VaultSessionState
    data class RecoveryRequired(val reason: String) : VaultSessionState
    data class Error(val message: String) : VaultSessionState
}

/**
 * Volatile in-memory subkeys derived from the unwrapped Vault Encryption Key (VEK).
 * Wiped immediately when the vault locks.
 */
class ActiveVaultKeys(
    val vaultId: String,
    val keyVersion: Int,
    private val vek: ByteArray,
    val recordKey: ByteArray,
    val folderKey: ByteArray,
    val totpKey: ByteArray,
    val auditKey: ByteArray,
    val historyKey: ByteArray
) {
    fun copyVek(): ByteArray = vek.copyOf()

    fun wipeAll() {
        vek.wipe()
        recordKey.wipe()
        folderKey.wipe()
        totpKey.wipe()
        auditKey.wipe()
        historyKey.wipe()
    }
}

/**
 * Manages the Vault authentication lifecycle, key derivation, biometric unwrapping,
 * auto-lock policies, and immediate volatile key erasure on lock.
 */
class VaultSessionManager(
    private val configDao: VaultConfigDao,
    private val cryptoEngine: VaultCryptoEngine = VaultCryptoEngine(),
    private val keystoreManager: KeystoreManager = KeystoreManager()
) {
    private val mutex = Mutex()
    private val _sessionState = MutableStateFlow<VaultSessionState>(VaultSessionState.Uninitialized)
    val sessionState: StateFlow<VaultSessionState> = _sessionState.asStateFlow()

    @Volatile
    private var activeKeys: ActiveVaultKeys? = null

    @Volatile
    private var lastActivityMillis: Long = System.currentTimeMillis()

    @Volatile
    private var backgroundedAtMillis: Long? = null

    private var onVaultLockedCallback: (() -> Unit)? = null

    fun setOnVaultLockedListener(listener: () -> Unit) {
        onVaultLockedCallback = listener
    }

    fun getActiveKeysOrNull(): ActiveVaultKeys? = activeKeys

    suspend fun loadInitialState(vaultId: String = VaultEntry.DEFAULT_VAULT_ID) = mutex.withLock {
        val config = configDao.getConfig(vaultId)
        _sessionState.value = if (config == null) {
            VaultSessionState.Uninitialized
        } else {
            VaultSessionState.Locked(
                biometricEnabled = config.biometricEnabled &&
                    config.biometricWrappedVekIv != null &&
                    config.biometricWrappedVekCiphertext != null,
                passwordHint = config.passwordHint,
                failedAttempts = config.failedAttempts,
                lockoutUntilMillis = config.lockoutUntilMillis
            )
        }
    }

    suspend fun getVaultConfig(vaultId: String = VaultEntry.DEFAULT_VAULT_ID): VaultConfigEntity? {
        return configDao.getConfig(vaultId)
    }

    /**
     * First-launch initialization: generates random 256-bit VEK, derives KEK via Argon2id,
     * wraps VEK with AES-256-GCM, persists encrypted metadata, and unlocks session.
     */
    suspend fun createNewVault(
        masterPassword: CharArray,
        kdfProfile: KdfProfile,
        passwordHint: String?,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Result<ActiveVaultKeys> = mutex.withLock {
        _sessionState.value = VaultSessionState.Unlocking("Generating 256-bit Vault Key & deriving Argon2id KEK…")
        return try {
            val resultKeys = withContext(Dispatchers.Default) {
                val kdfConfig = KdfConfig.fromProfile(kdfProfile)
                val salt = cryptoEngine.generateSalt()
                val kek = cryptoEngine.deriveKek(masterPassword, salt, kdfConfig)
                val vek = cryptoEngine.generateVaultKey()
                try {
                    val wrapped = cryptoEngine.wrapVaultKey(
                        vaultKey = vek,
                        kek = kek,
                        vaultId = vaultId,
                        keyVersion = 1
                    )
                    val entity = VaultConfigEntity(
                        vaultId = vaultId,
                        kdfAlgorithm = kdfConfig.algorithm,
                        kdfVersion = kdfConfig.version,
                        kdfMemoryKiB = kdfConfig.memoryKiB,
                        kdfIterations = kdfConfig.iterations,
                        kdfParallelism = kdfConfig.parallelism,
                        salt = salt,
                        wrappedVekNonce = wrapped.nonce,
                        wrappedVekCiphertext = wrapped.ciphertext,
                        keyVersion = 1,
                        formatVersion = VaultCryptoEngine.FORMAT_VERSION,
                        biometricEnabled = false,
                        passwordHint = passwordHint?.trim()?.takeIf { it.isNotEmpty() }
                    )
                    configDao.upsertConfig(entity)
                    deriveActiveKeySet(vaultId, 1, vek)
                } finally {
                    kek.wipe()
                    vek.wipe()
                }
            }
            replaceActiveKeys(resultKeys)
            lastActivityMillis = System.currentTimeMillis()
            _sessionState.value = VaultSessionState.Unlocked(vaultId, resultKeys.keyVersion)
            Result.success(resultKeys)
        } catch (e: Exception) {
            _sessionState.value = VaultSessionState.Uninitialized
            Result.failure(e)
        } finally {
            masterPassword.wipe()
        }
    }

    suspend fun unlockWithMasterPassword(
        masterPassword: CharArray,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Result<ActiveVaultKeys> = mutex.withLock {
        val config = configDao.getConfig(vaultId)
            ?: return Result.failure(IllegalStateException("Vault is not initialized"))

        val now = System.currentTimeMillis()
        if (config.lockoutUntilMillis > now) {
            val remainingSec = ((config.lockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
            masterPassword.wipe()
            return Result.failure(VaultCryptoException("Too many failed attempts. Retry in ${remainingSec}s."))
        }

        _sessionState.value = VaultSessionState.Unlocking("Verifying master passphrase via Argon2id…")
        return try {
            val keys = withContext(Dispatchers.Default) {
                val kdfConfig = KdfConfig(
                    algorithm = config.kdfAlgorithm,
                    version = config.kdfVersion,
                    memoryKiB = config.kdfMemoryKiB,
                    iterations = config.kdfIterations,
                    parallelism = config.kdfParallelism
                )
                val kek = cryptoEngine.deriveKek(masterPassword, config.salt, kdfConfig)
                val vek = try {
                    cryptoEngine.unwrapVaultKey(
                        wrappedPayload = EncryptedPayload(
                            nonce = config.wrappedVekNonce,
                            ciphertext = config.wrappedVekCiphertext,
                            keyVersion = config.keyVersion,
                            formatVersion = config.formatVersion
                        ),
                        kek = kek,
                        vaultId = vaultId
                    )
                } finally {
                    kek.wipe()
                }
                try {
                    deriveActiveKeySet(vaultId, config.keyVersion, vek)
                } finally {
                    vek.wipe()
                }
            }

            if (config.failedAttempts > 0 || config.lockoutUntilMillis > 0L) {
                configDao.updateFailureState(vaultId, 0, 0L)
            }
            replaceActiveKeys(keys)
            lastActivityMillis = System.currentTimeMillis()
            _sessionState.value = VaultSessionState.Unlocked(vaultId, keys.keyVersion)
            Result.success(keys)
        } catch (e: Exception) {
            val nextFailures = config.failedAttempts + 1
            val delayMillis = when {
                nextFailures < 3 -> 0L
                nextFailures == 3 -> 5_000L
                nextFailures == 4 -> 15_000L
                nextFailures == 5 -> 30_000L
                else -> 60_000L
            }
            val lockoutUntil = if (delayMillis > 0L) System.currentTimeMillis() + delayMillis else 0L
            configDao.updateFailureState(vaultId, nextFailures, lockoutUntil)
            _sessionState.value = VaultSessionState.Locked(
                biometricEnabled = config.biometricEnabled &&
                    config.biometricWrappedVekIv != null &&
                    config.biometricWrappedVekCiphertext != null,
                passwordHint = config.passwordHint,
                failedAttempts = nextFailures,
                lockoutUntilMillis = lockoutUntil
            )
            Result.failure(VaultCryptoException("Incorrect master password.", e))
        } finally {
            masterPassword.wipe()
        }
    }

    /**
     * Completes hardware-backed biometric unlock using the BiometricPrompt-authenticated Cipher.
     */
    suspend fun unlockWithBiometricCipher(
        authenticatedCipher: Cipher,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Result<ActiveVaultKeys> = mutex.withLock {
        val config = configDao.getConfig(vaultId)
            ?: return Result.failure(IllegalStateException("Vault is not initialized"))
        val wrappedCiphertext = config.biometricWrappedVekCiphertext
            ?: return Result.failure(VaultCryptoException("Biometric key material missing. Use master password."))

        return try {
            val keys = withContext(Dispatchers.Default) {
                val vek = authenticatedCipher.doFinal(wrappedCiphertext)
                try {
                    deriveActiveKeySet(vaultId, config.keyVersion, vek)
                } finally {
                    vek.wipe()
                }
            }
            configDao.updateFailureState(vaultId, 0, 0L)
            replaceActiveKeys(keys)
            lastActivityMillis = System.currentTimeMillis()
            _sessionState.value = VaultSessionState.Unlocked(vaultId, keys.keyVersion)
            Result.success(keys)
        } catch (e: Exception) {
            if (keystoreManager.isInvalidatedError(e)) {
                disableBiometricUnlockInternal(vaultId)
            }
            loadLockedStateInternal(vaultId)
            Result.failure(VaultCryptoException("Biometric key decryption failed. Unlock with master password.", e))
        }
    }

    /**
     * Wraps the currently active VEK with a BiometricPrompt-authenticated Android Keystore Cipher.
     */
    suspend fun completeBiometricEnrollment(
        authenticatedEncryptCipher: Cipher,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Result<Unit> = mutex.withLock {
        val keys = activeKeys ?: return Result.failure(IllegalStateException("Vault must be unlocked"))
        val config = configDao.getConfig(vaultId)
            ?: return Result.failure(IllegalStateException("Vault config missing"))

        return try {
            val vekCopy = keys.copyVek()
            val wrappedBytes = try {
                authenticatedEncryptCipher.doFinal(vekCopy)
            } finally {
                vekCopy.wipe()
            }
            val iv = authenticatedEncryptCipher.iv
            configDao.upsertConfig(
                config.copy(
                    biometricEnabled = true,
                    biometricWrappedVekIv = iv,
                    biometricWrappedVekCiphertext = wrappedBytes
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun disableBiometricUnlock(vaultId: String = VaultEntry.DEFAULT_VAULT_ID) = mutex.withLock {
        disableBiometricUnlockInternal(vaultId)
    }

    private suspend fun disableBiometricUnlockInternal(vaultId: String) {
        keystoreManager.deleteBiometricKey()
        val config = configDao.getConfig(vaultId) ?: return
        configDao.upsertConfig(
            config.copy(
                biometricEnabled = false,
                biometricWrappedVekIv = null,
                biometricWrappedVekCiphertext = null
            )
        )
    }

    /**
     * Changes the master password by verifying the current password, generating a fresh salt,
     * deriving a new Argon2id KEK, and re-wrapping the existing VEK transactionally.
     */
    suspend fun changeMasterPassword(
        currentPassword: CharArray,
        newPassword: CharArray,
        newProfile: KdfProfile,
        newHint: String?,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Result<Unit> = mutex.withLock {
        val config = configDao.getConfig(vaultId)
            ?: return Result.failure(IllegalStateException("Vault not initialized"))
        return try {
            withContext(Dispatchers.Default) {
                val oldKdf = KdfConfig(
                    algorithm = config.kdfAlgorithm,
                    version = config.kdfVersion,
                    memoryKiB = config.kdfMemoryKiB,
                    iterations = config.kdfIterations,
                    parallelism = config.kdfParallelism
                )
                val oldKek = cryptoEngine.deriveKek(currentPassword, config.salt, oldKdf)
                val vek = try {
                    cryptoEngine.unwrapVaultKey(
                        wrappedPayload = EncryptedPayload(
                            nonce = config.wrappedVekNonce,
                            ciphertext = config.wrappedVekCiphertext,
                            keyVersion = config.keyVersion,
                            formatVersion = config.formatVersion
                        ),
                        kek = oldKek,
                        vaultId = vaultId
                    )
                } finally {
                    oldKek.wipe()
                }

                val newKdf = KdfConfig.fromProfile(newProfile)
                val freshSalt = cryptoEngine.generateSalt()
                val newKek = cryptoEngine.deriveKek(newPassword, freshSalt, newKdf)
                try {
                    val rewrapped = cryptoEngine.wrapVaultKey(
                        vaultKey = vek,
                        kek = newKek,
                        vaultId = vaultId,
                        keyVersion = config.keyVersion
                    )
                    configDao.upsertConfig(
                        config.copy(
                            kdfAlgorithm = newKdf.algorithm,
                            kdfVersion = newKdf.version,
                            kdfMemoryKiB = newKdf.memoryKiB,
                            kdfIterations = newKdf.iterations,
                            kdfParallelism = newKdf.parallelism,
                            salt = freshSalt,
                            wrappedVekNonce = rewrapped.nonce,
                            wrappedVekCiphertext = rewrapped.ciphertext,
                            passwordHint = newHint?.trim()?.takeIf { it.isNotEmpty() }
                        )
                    )
                } finally {
                    newKek.wipe()
                    vek.wipe()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(VaultCryptoException("Current master password verification failed.", e))
        } finally {
            currentPassword.wipe()
            newPassword.wipe()
        }
    }

    suspend fun verifyMasterPassword(
        candidate: CharArray,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ): Boolean {
        val config = configDao.getConfig(vaultId) ?: return false
        return try {
            withContext(Dispatchers.Default) {
                val kdf = KdfConfig(
                    algorithm = config.kdfAlgorithm,
                    version = config.kdfVersion,
                    memoryKiB = config.kdfMemoryKiB,
                    iterations = config.kdfIterations,
                    parallelism = config.kdfParallelism
                )
                val kek = cryptoEngine.deriveKek(candidate, config.salt, kdf)
                val vek = try {
                    cryptoEngine.unwrapVaultKey(
                        wrappedPayload = EncryptedPayload(
                            nonce = config.wrappedVekNonce,
                            ciphertext = config.wrappedVekCiphertext,
                            keyVersion = config.keyVersion,
                            formatVersion = config.formatVersion
                        ),
                        kek = kek,
                        vaultId = vaultId
                    )
                } finally {
                    kek.wipe()
                }
                vek.wipe()
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            candidate.wipe()
        }
    }

    suspend fun lockVault(vaultId: String = VaultEntry.DEFAULT_VAULT_ID) = mutex.withLock {
        if (_sessionState.value is VaultSessionState.Uninitialized) return
        _sessionState.value = VaultSessionState.Locking
        activeKeys?.wipeAll()
        activeKeys = null
        onVaultLockedCallback?.invoke()
        loadLockedStateInternal(vaultId)
    }

    fun recordUserActivity() {
        lastActivityMillis = System.currentTimeMillis()
    }

    fun markAppBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
    }

    suspend fun evaluateAutoLockOnResume(
        timeoutSeconds: Int,
        lockOnBackground: Boolean,
        vaultId: String = VaultEntry.DEFAULT_VAULT_ID
    ) {
        if (_sessionState.value !is VaultSessionState.Unlocked) return
        val now = System.currentTimeMillis()
        val bgAt = backgroundedAtMillis
        backgroundedAtMillis = null

        val shouldLockForBackground = lockOnBackground && bgAt != null && timeoutSeconds == 0
        val elapsedBackgroundSec = if (bgAt != null) (now - bgAt) / 1000L else 0L
        val elapsedInactivitySec = (now - lastActivityMillis) / 1000L

        if (shouldLockForBackground ||
            (timeoutSeconds > 0 && (elapsedInactivitySec >= timeoutSeconds || elapsedBackgroundSec >= timeoutSeconds))
        ) {
            lockVault(vaultId)
        }
    }

    private suspend fun loadLockedStateInternal(vaultId: String) {
        val config = configDao.getConfig(vaultId)
        _sessionState.value = if (config == null) {
            VaultSessionState.Uninitialized
        } else {
            VaultSessionState.Locked(
                biometricEnabled = config.biometricEnabled &&
                    config.biometricWrappedVekIv != null &&
                    config.biometricWrappedVekCiphertext != null,
                passwordHint = config.passwordHint,
                failedAttempts = config.failedAttempts,
                lockoutUntilMillis = config.lockoutUntilMillis
            )
        }
    }

    private fun replaceActiveKeys(newKeys: ActiveVaultKeys) {
        activeKeys?.wipeAll()
        activeKeys = newKeys
    }

    private fun deriveActiveKeySet(vaultId: String, keyVersion: Int, vek: ByteArray): ActiveVaultKeys {
        return ActiveVaultKeys(
            vaultId = vaultId,
            keyVersion = keyVersion,
            vek = vek.copyOf(),
            recordKey = cryptoEngine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_RECORDS),
            folderKey = cryptoEngine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_FOLDERS),
            totpKey = cryptoEngine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_TOTP),
            auditKey = cryptoEngine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_AUDIT),
            historyKey = cryptoEngine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_HISTORY)
        )
    }
}
