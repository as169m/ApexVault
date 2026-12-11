package com.example.core.crypto

import com.example.core.model.KdfProfile
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.HKDFParameters
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class KdfConfig(
    val algorithm: String = ALGORITHM_ARGON2ID,
    val version: Int = ARGON2_VERSION_13,
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int
) {
    companion object {
        const val ALGORITHM_ARGON2ID = "ARGON2ID"
        const val ARGON2_VERSION_13 = Argon2Parameters.ARGON2_VERSION_13

        // Security minimums to prevent downgrade attacks
        const val MIN_MEMORY_KIB = 16_384
        const val MIN_ITERATIONS = 2
        const val MIN_PARALLELISM = 1

        // Upper resource limits to prevent backup import DoS / OOM
        const val MAX_MEMORY_KIB = 262_144
        const val MAX_ITERATIONS = 16
        const val MAX_PARALLELISM = 8

        fun fromProfile(profile: KdfProfile): KdfConfig = KdfConfig(
            memoryKiB = profile.memoryKiB,
            iterations = profile.iterations,
            parallelism = profile.parallelism
        )
    }

    fun validateForProduction() {
        require(algorithm == ALGORITHM_ARGON2ID) { "Unsupported KDF algorithm: $algorithm" }
        require(memoryKiB in MIN_MEMORY_KIB..MAX_MEMORY_KIB) {
            "Argon2id memory cost ($memoryKiB KiB) outside safe bounds [$MIN_MEMORY_KIB..$MAX_MEMORY_KIB]"
        }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Argon2id iterations ($iterations) outside safe bounds [$MIN_ITERATIONS..$MAX_ITERATIONS]"
        }
        require(parallelism in MIN_PARALLELISM..MAX_PARALLELISM) {
            "Argon2id parallelism ($parallelism) outside safe bounds [$MIN_PARALLELISM..$MAX_PARALLELISM]"
        }
    }
}

data class EncryptedPayload(
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int = 1,
    val formatVersion: Int = VaultCryptoEngine.FORMAT_VERSION
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedPayload) return false
        return nonce.contentEquals(other.nonce) &&
            ciphertext.contentEquals(other.ciphertext) &&
            keyVersion == other.keyVersion &&
            formatVersion == other.formatVersion
    }

    override fun hashCode(): Int {
        var result = nonce.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        result = 31 * result + keyVersion
        result = 31 * result + formatVersion
        return result
    }
}

class VaultCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Core authenticated cryptographic engine for Apex Vault.
 *
 * Implements:
 * - Argon2id (RFC 9106) password-based key derivation via Bouncy Castle
 * - HKDF-SHA256 (RFC 5869) domain-separated subkey derivation
 * - AES-256-GCM authenticated encryption with 96-bit CSPRNG nonces and structured AAD
 */
class VaultCryptoEngine(
    private val secureRandom: SecureRandom = SecureRandom()
) {
    companion object {
        const val FORMAT_VERSION = 1
        const val KEY_LENGTH_BYTES = 32 // 256-bit
        const val SALT_LENGTH_BYTES = 32 // 256-bit
        const val GCM_NONCE_LENGTH_BYTES = 12 // 96-bit standard GCM nonce
        const val GCM_TAG_LENGTH_BITS = 128

        const val DOMAIN_RECORDS = "apex.vault.v1.records"
        const val DOMAIN_FOLDERS = "apex.vault.v1.folders"
        const val DOMAIN_TOTP = "apex.vault.v1.totp"
        const val DOMAIN_AUDIT = "apex.vault.v1.audit"
        const val DOMAIN_HISTORY = "apex.vault.v1.history"

        fun buildRecordAad(
            vaultId: String,
            recordId: String,
            recordType: String,
            keyVersion: Int,
            formatVersion: Int = FORMAT_VERSION
        ): ByteArray = "v$formatVersion|$vaultId|$recordId|$recordType|k$keyVersion"
            .toByteArray(StandardCharsets.UTF_8)

        fun buildWrapAad(
            vaultId: String,
            keyVersion: Int,
            formatVersion: Int = FORMAT_VERSION
        ): ByteArray = "apex-vault-vek-wrap|v$formatVersion|$vaultId|k$keyVersion"
            .toByteArray(StandardCharsets.UTF_8)
    }

    fun generateRandomBytes(length: Int): ByteArray {
        require(length > 0) { "Length must be positive" }
        return ByteArray(length).also { secureRandom.nextBytes(it) }
    }

    fun generateVaultKey(): ByteArray = generateRandomBytes(KEY_LENGTH_BYTES)

    fun generateSalt(): ByteArray = generateRandomBytes(SALT_LENGTH_BYTES)

    /**
     * Derives a 256-bit Key Encryption Key (KEK) from a password using Argon2id.
     */
    fun deriveKek(
        password: CharArray,
        salt: ByteArray,
        config: KdfConfig,
        enforceProductionBounds: Boolean = true
    ): ByteArray {
        if (enforceProductionBounds) {
            config.validateForProduction()
        } else {
            require(config.memoryKiB in 8..KdfConfig.MAX_MEMORY_KIB)
            require(config.iterations in 1..KdfConfig.MAX_ITERATIONS)
            require(config.parallelism in 1..KdfConfig.MAX_PARALLELISM)
        }
        require(salt.size >= 8) { "Salt must be at least 8 bytes" }

        val passwordBytes = charArrayToUtf8Bytes(password)
        return try {
            deriveArgon2idRaw(
                passwordBytes = passwordBytes,
                salt = salt,
                memoryKiB = config.memoryKiB,
                iterations = config.iterations,
                parallelism = config.parallelism,
                outputLength = KEY_LENGTH_BYTES
            )
        } finally {
            passwordBytes.wipe()
        }
    }

    /**
     * Low-level Argon2id entry point for RFC 9106 test-vector verification.
     */
    fun deriveArgon2idRaw(
        passwordBytes: ByteArray,
        salt: ByteArray,
        memoryKiB: Int,
        iterations: Int,
        parallelism: Int,
        outputLength: Int,
        secret: ByteArray? = null,
        associatedData: ByteArray? = null
    ): ByteArray {
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKiB)
            .withIterations(iterations)
            .withParallelism(parallelism)

        if (secret != null && secret.isNotEmpty()) {
            builder.withSecret(secret)
        }
        if (associatedData != null && associatedData.isNotEmpty()) {
            builder.withAdditional(associatedData)
        }

        val generator = Argon2BytesGenerator()
        generator.init(builder.build())
        val output = ByteArray(outputLength)
        generator.generateBytes(passwordBytes, output, 0, outputLength)
        return output
    }

    /**
     * Domain-separated 256-bit subkey derivation using HKDF-SHA256.
     */
    fun deriveSubkey(
        vaultEncryptionKey: ByteArray,
        domainInfo: String,
        salt: ByteArray? = null
    ): ByteArray {
        require(vaultEncryptionKey.size == KEY_LENGTH_BYTES) { "VEK must be 256 bits" }
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        val infoBytes = domainInfo.toByteArray(StandardCharsets.UTF_8)
        hkdf.init(HKDFParameters(vaultEncryptionKey, salt, infoBytes))
        val subkey = ByteArray(KEY_LENGTH_BYTES)
        hkdf.generateBytes(subkey, 0, KEY_LENGTH_BYTES)
        return subkey
    }

    /**
     * Wraps the random Vault Encryption Key (VEK) under the password-derived KEK using AES-256-GCM.
     */
    fun wrapVaultKey(
        vaultKey: ByteArray,
        kek: ByteArray,
        vaultId: String,
        keyVersion: Int = 1
    ): EncryptedPayload {
        require(vaultKey.size == KEY_LENGTH_BYTES) { "VEK must be 32 bytes" }
        val aad = buildWrapAad(vaultId = vaultId, keyVersion = keyVersion)
        return encryptBytes(
            plaintext = vaultKey,
            key = kek,
            aad = aad,
            keyVersion = keyVersion
        )
    }

    /**
     * Unwraps the random Vault Encryption Key (VEK) using the password-derived KEK.
     * Throws [VaultCryptoException] if the master password is incorrect or data was tampered.
     */
    fun unwrapVaultKey(
        wrappedPayload: EncryptedPayload,
        kek: ByteArray,
        vaultId: String
    ): ByteArray {
        val aad = buildWrapAad(
            vaultId = vaultId,
            keyVersion = wrappedPayload.keyVersion,
            formatVersion = wrappedPayload.formatVersion
        )
        return decryptBytes(payload = wrappedPayload, key = kek, aad = aad)
    }

    fun encryptRecord(
        plaintextUtf8: String,
        subkey: ByteArray,
        vaultId: String,
        recordId: String,
        recordType: String,
        keyVersion: Int = 1
    ): EncryptedPayload {
        val aad = buildRecordAad(vaultId, recordId, recordType, keyVersion)
        val plainBytes = plaintextUtf8.toByteArray(StandardCharsets.UTF_8)
        return try {
            encryptBytes(plainBytes, subkey, aad, keyVersion)
        } finally {
            plainBytes.wipe()
        }
    }

    fun decryptRecord(
        payload: EncryptedPayload,
        subkey: ByteArray,
        vaultId: String,
        recordId: String,
        recordType: String
    ): String {
        val aad = buildRecordAad(
            vaultId = vaultId,
            recordId = recordId,
            recordType = recordType,
            keyVersion = payload.keyVersion,
            formatVersion = payload.formatVersion
        )
        val plainBytes = decryptBytes(payload, subkey, aad)
        return try {
            String(plainBytes, StandardCharsets.UTF_8)
        } finally {
            plainBytes.wipe()
        }
    }

    fun encryptBytes(
        plaintext: ByteArray,
        key: ByteArray,
        aad: ByteArray,
        keyVersion: Int = 1
    ): EncryptedPayload {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        val nonce = generateRandomBytes(GCM_NONCE_LENGTH_BYTES)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(key, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce))
            if (aad.isNotEmpty()) {
                cipher.updateAAD(aad)
            }
            val ciphertext = cipher.doFinal(plaintext)
            EncryptedPayload(
                nonce = nonce,
                ciphertext = ciphertext,
                keyVersion = keyVersion,
                formatVersion = FORMAT_VERSION
            )
        } catch (e: GeneralSecurityException) {
            throw VaultCryptoException("AES-256-GCM encryption failed", e)
        }
    }

    fun decryptBytes(
        payload: EncryptedPayload,
        key: ByteArray,
        aad: ByteArray
    ): ByteArray {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        if (payload.nonce.size != GCM_NONCE_LENGTH_BYTES) {
            throw VaultCryptoException("Invalid GCM nonce length: ${payload.nonce.size}")
        }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(key, "AES")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey,
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, payload.nonce)
            )
            if (aad.isNotEmpty()) {
                cipher.updateAAD(aad)
            }
            cipher.doFinal(payload.ciphertext)
        } catch (e: AEADBadTagException) {
            throw VaultCryptoException("Authentication failed: invalid key or tampered ciphertext", e)
        } catch (e: GeneralSecurityException) {
            throw VaultCryptoException("AES-256-GCM decryption failed", e)
        }
    }

    private fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
        val buffer = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(chars))
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        if (buffer.hasArray()) {
            buffer.array().fill(0)
        }
        return bytes
    }
}

fun ByteArray.wipe() {
    fill(0)
}

fun CharArray.wipe() {
    fill('\u0000')
}
