package com.example.core.crypto

import com.example.core.model.AuthenticatorAccount
import com.example.core.model.KdfProfile
import com.example.core.model.VaultEntry
import com.example.core.model.VaultFolder
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

@Serializable
data class BackupPublicHeader(
    val magic: String = MAGIC,
    val formatVersion: Int = FORMAT_VERSION,
    val kdfAlgorithm: String = KdfConfig.ALGORITHM_ARGON2ID,
    val kdfVersion: Int = KdfConfig.ARGON2_VERSION_13,
    val kdfMemoryKiB: Int,
    val kdfIterations: Int,
    val kdfParallelism: Int,
    val saltBase64: String,
    val cipher: String = "AES-256-GCM"
) {
    companion object {
        const val MAGIC = "APEXVAULT"
        const val FORMAT_VERSION = 1
    }

    fun toCanonicalAad(): ByteArray {
        val canonical = "$magic|$formatVersion|$kdfAlgorithm|$kdfVersion|" +
            "$kdfMemoryKiB|$kdfIterations|$kdfParallelism|$saltBase64|$cipher"
        return canonical.toByteArray(StandardCharsets.UTF_8)
    }
}

@Serializable
data class BackupContainerEnvelope(
    val header: BackupPublicHeader,
    val nonceBase64: String,
    val ciphertextBase64: String
)

@Serializable
data class BackupManifest(
    val backupId: String = UUID.randomUUID().toString(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0",
    val schemaVersion: Int = 1,
    val entries: List<VaultEntry>,
    val folders: List<VaultFolder>,
    val authenticators: List<AuthenticatorAccount>
)

data class BackupVerificationResult(
    val valid: Boolean,
    val formatVersion: Int,
    val entryCount: Int,
    val folderCount: Int,
    val authenticatorCount: Int,
    val createdAtMillis: Long,
    val message: String
)

/**
 * Portable password-based authenticated backup engine (.apexvault format v1).
 *
 * - Independent of Android Keystore (recoverable on another device with the backup password).
 * - Public header contains only non-secret KDF/cipher parameters and is authenticated via AAD.
 * - Strict KDF resource bounds protect against DoS/OOM from untrusted backup files.
 */
class VaultBackupEngine(
    private val cryptoEngine: VaultCryptoEngine = VaultCryptoEngine()
) {
    companion object {
        private const val MAX_CONTAINER_BYTES = 16 * 1024 * 1024 // 16 MiB safety cap
    }

    private val json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        prettyPrint = false
    }

    fun createEncryptedBackup(
        backupPassword: CharArray,
        entries: List<VaultEntry>,
        folders: List<VaultFolder>,
        authenticators: List<AuthenticatorAccount>,
        kdfConfig: KdfConfig = KdfConfig.fromProfile(KdfProfile.STRONG),
        enforceProductionBounds: Boolean = true
    ): String {
        val salt = cryptoEngine.generateSalt()
        val header = BackupPublicHeader(
            kdfMemoryKiB = kdfConfig.memoryKiB,
            kdfIterations = kdfConfig.iterations,
            kdfParallelism = kdfConfig.parallelism,
            saltBase64 = Base64.getEncoder().encodeToString(salt)
        )

        val manifest = BackupManifest(
            entries = entries,
            folders = folders,
            authenticators = authenticators
        )
        val manifestBytes = json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8)
        val key = cryptoEngine.deriveKek(
            password = backupPassword,
            salt = salt,
            config = kdfConfig,
            enforceProductionBounds = enforceProductionBounds
        )
        return try {
            val encrypted = cryptoEngine.encryptBytes(
                plaintext = manifestBytes,
                key = key,
                aad = header.toCanonicalAad()
            )
            val envelope = BackupContainerEnvelope(
                header = header,
                nonceBase64 = Base64.getEncoder().encodeToString(encrypted.nonce),
                ciphertextBase64 = Base64.getEncoder().encodeToString(encrypted.ciphertext)
            )
            json.encodeToString(envelope)
        } finally {
            key.wipe()
            manifestBytes.wipe()
        }
    }

    fun decryptAndValidateBackup(
        rawContainer: String,
        backupPassword: CharArray,
        enforceProductionBounds: Boolean = true
    ): BackupManifest {
        if (rawContainer.length > MAX_CONTAINER_BYTES) {
            throw VaultCryptoException("Backup container exceeds maximum allowed size")
        }
        val envelope = try {
            json.decodeFromString<BackupContainerEnvelope>(rawContainer)
        } catch (e: Exception) {
            throw VaultCryptoException("Invalid .apexvault backup container format", e)
        }

        val header = envelope.header
        if (header.magic != BackupPublicHeader.MAGIC) {
            throw VaultCryptoException("Unrecognized backup file magic header")
        }
        if (header.formatVersion != BackupPublicHeader.FORMAT_VERSION) {
            throw VaultCryptoException("Unsupported backup format version: ${header.formatVersion}")
        }
        if (header.kdfAlgorithm != KdfConfig.ALGORITHM_ARGON2ID || header.cipher != "AES-256-GCM") {
            throw VaultCryptoException("Unsupported cryptographic parameters in backup header")
        }

        val kdfConfig = KdfConfig(
            algorithm = header.kdfAlgorithm,
            version = header.kdfVersion,
            memoryKiB = header.kdfMemoryKiB,
            iterations = header.kdfIterations,
            parallelism = header.kdfParallelism
        )

        // Always enforce DoS upper bounds regardless of test mode
        if (kdfConfig.memoryKiB > KdfConfig.MAX_MEMORY_KIB ||
            kdfConfig.iterations > KdfConfig.MAX_ITERATIONS ||
            kdfConfig.parallelism > KdfConfig.MAX_PARALLELISM
        ) {
            throw VaultCryptoException("Backup KDF parameters exceed safe device resource limits")
        }
        if (enforceProductionBounds) {
            try {
                kdfConfig.validateForProduction()
            } catch (e: IllegalArgumentException) {
                throw VaultCryptoException(e.message ?: "Unsafe KDF parameters", e)
            }
        }

        val salt = decodeBase64Strict(header.saltBase64, "salt")
        val nonce = decodeBase64Strict(envelope.nonceBase64, "nonce")
        val ciphertext = decodeBase64Strict(envelope.ciphertextBase64, "ciphertext")

        val key = cryptoEngine.deriveKek(
            password = backupPassword,
            salt = salt,
            config = kdfConfig,
            enforceProductionBounds = enforceProductionBounds
        )
        return try {
            val plainBytes = cryptoEngine.decryptBytes(
                payload = EncryptedPayload(
                    nonce = nonce,
                    ciphertext = ciphertext,
                    formatVersion = header.formatVersion
                ),
                key = key,
                aad = header.toCanonicalAad()
            )
            try {
                val manifestJson = String(plainBytes, StandardCharsets.UTF_8)
                json.decodeFromString<BackupManifest>(manifestJson)
            } finally {
                plainBytes.wipe()
            }
        } finally {
            key.wipe()
        }
    }

    fun verifyBackup(
        rawContainer: String,
        backupPassword: CharArray,
        enforceProductionBounds: Boolean = true
    ): BackupVerificationResult {
        return try {
            val manifest = decryptAndValidateBackup(rawContainer, backupPassword, enforceProductionBounds)
            BackupVerificationResult(
                valid = true,
                formatVersion = BackupPublicHeader.FORMAT_VERSION,
                entryCount = manifest.entries.size,
                folderCount = manifest.folders.size,
                authenticatorCount = manifest.authenticators.size,
                createdAtMillis = manifest.createdAtMillis,
                message = "Authenticated manifest verified (${manifest.entries.size} entries, ${manifest.authenticators.size} 2FA accounts)."
            )
        } catch (e: Exception) {
            BackupVerificationResult(
                valid = false,
                formatVersion = 0,
                entryCount = 0,
                folderCount = 0,
                authenticatorCount = 0,
                createdAtMillis = 0L,
                message = e.message ?: "Backup verification failed."
            )
        }
    }

    private fun decodeBase64Strict(value: String, label: String): ByteArray {
        return try {
            Base64.getDecoder().decode(value)
        } catch (e: IllegalArgumentException) {
            throw VaultCryptoException("Corrupted $label encoding in backup file", e)
        }
    }
}
