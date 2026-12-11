package com.example.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

data class KeystoreCapabilities(
    val keystoreAvailable: Boolean,
    val isHardwareBacked: Boolean,
    val isStrongBoxBacked: Boolean,
    val biometricKeyPresent: Boolean,
    val securityLevelLabel: String
)

/**
 * Manages device-bound Android Keystore AES-256-GCM keys used exclusively for
 * hardware-backed BiometricPrompt CryptoObject wrapping of the Vault Encryption Key.
 *
 * Portable backups NEVER depend on Android Keystore keys.
 */
class KeystoreManager {
    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val BIOMETRIC_KEY_ALIAS = "apex_vault_biometric_wrap_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    fun getOrCreateBiometricKey(): SecretKey {
        val existing = getExistingKey()
        if (existing != null) return existing
        return generateBiometricKey(tryStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
    }

    fun getExistingKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.getKey(BIOMETRIC_KEY_ALIAS, null) as? SecretKey
        } catch (_: Exception) {
            null
        }
    }

    fun deleteBiometricKey() {
        try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(BIOMETRIC_KEY_ALIAS)) {
                ks.deleteEntry(BIOMETRIC_KEY_ALIAS)
            }
        } catch (_: Exception) {
            // Ignored safely during cleanup
        }
    }

    /**
     * Initializes an encryption Cipher bound to BiometricPrompt CryptoObject.
     * Throws [KeyPermanentlyInvalidatedException] if biometrics changed since enrollment.
     */
    fun createEncryptCipher(): Cipher {
        val key = getOrCreateBiometricKey()
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
    }

    /**
     * Initializes a decryption Cipher bound to BiometricPrompt CryptoObject.
     * Throws [KeyPermanentlyInvalidatedException] if biometric enrollment changed.
     */
    fun createDecryptCipher(iv: ByteArray): Cipher {
        val key = getExistingKey()
            ?: throw VaultCryptoException("Biometric key not found. Unlock with master password.")
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
    }

    fun inspectCapabilities(): KeystoreCapabilities {
        return try {
            val key = getExistingKey()
            if (key == null) {
                return KeystoreCapabilities(
                    keystoreAvailable = true,
                    isHardwareBacked = false,
                    isStrongBoxBacked = false,
                    biometricKeyPresent = false,
                    securityLevelLabel = "Android Keystore ready (biometric key not enrolled)"
                )
            }
            val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
            val keyInfo = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
            val strongBox = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
            } else {
                false
            }
            val hardwareBacked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                    keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
            } else {
                @Suppress("DEPRECATION")
                keyInfo.isInsideSecureHardware
            }
            val label = when {
                strongBox -> "StrongBox Hardware Security Module"
                hardwareBacked -> "Hardware-Backed TEE Keystore"
                else -> "Software-Backed Keystore"
            }
            KeystoreCapabilities(
                keystoreAvailable = true,
                isHardwareBacked = hardwareBacked,
                isStrongBoxBacked = strongBox,
                biometricKeyPresent = true,
                securityLevelLabel = label
            )
        } catch (_: Exception) {
            KeystoreCapabilities(
                keystoreAvailable = false,
                isHardwareBacked = false,
                isStrongBoxBacked = false,
                biometricKeyPresent = false,
                securityLevelLabel = "Keystore inspection unavailable on this runtime"
            )
        }
    }

    private fun generateBiometricKey(tryStrongBox: Boolean): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            BIOMETRIC_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        if (tryStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(true)
        }

        return try {
            keyGenerator.init(builder.build())
            keyGenerator.generateKey()
        } catch (e: Exception) {
            if (tryStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                (e is StrongBoxUnavailableException || e.cause is StrongBoxUnavailableException)
            ) {
                generateBiometricKey(tryStrongBox = false)
            } else {
                throw VaultCryptoException("Failed to create Android Keystore biometric key", e)
            }
        }
    }

    fun isInvalidatedError(throwable: Throwable): Boolean {
        return throwable is KeyPermanentlyInvalidatedException ||
            throwable.cause is KeyPermanentlyInvalidatedException
    }
}
