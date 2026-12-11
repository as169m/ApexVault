package com.example

import com.example.core.crypto.KdfConfig
import com.example.core.crypto.VaultCryptoEngine
import com.example.core.crypto.VaultCryptoException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Cryptographic security tests for Argon2id (RFC 9106), HKDF-SHA256 domain separation,
 * AES-256-GCM authentication, nonce uniqueness, and AAD record-substitution defense.
 */
class VaultCryptoEngineTest {

    private val engine = VaultCryptoEngine()

    @Test
    fun `RFC 9106 Section 5_3 Argon2id official test vector matches exact output`() {
        // RFC 9106 Section 5.3 Argon2id (v=19, t=3, m=32 KiB, p=4, tagLen=32)
        val password = ByteArray(32) { 0x01 }
        val salt = ByteArray(16) { 0x02 }
        val secret = ByteArray(8) { 0x03 }
        val ad = ByteArray(12) { 0x04 }

        val derived = engine.deriveArgon2idRaw(
            passwordBytes = password,
            salt = salt,
            memoryKiB = 32,
            iterations = 3,
            parallelism = 4,
            outputLength = 32,
            secret = secret,
            associatedData = ad
        )

        val expectedHex = "0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659"
        val actualHex = derived.joinToString("") { "%02x".format(it) }
        assertEquals(expectedHex, actualHex)
    }

    @Test
    fun `encrypting same plaintext twice produces unique nonces and ciphertexts`() {
        val key = engine.generateVaultKey()
        val p1 = engine.encryptRecord("synthetic-secret-1", key, "v1", "rec-1", "entry")
        val p2 = engine.encryptRecord("synthetic-secret-1", key, "v1", "rec-1", "entry")

        assertFalse(p1.nonce.contentEquals(p2.nonce))
        assertFalse(p1.ciphertext.contentEquals(p2.ciphertext))
        assertEquals("synthetic-secret-1", engine.decryptRecord(p1, key, "v1", "rec-1", "entry"))
        assertEquals("synthetic-secret-1", engine.decryptRecord(p2, key, "v1", "rec-1", "entry"))
    }

    @Test
    fun `modified ciphertext or authentication tag is rejected`() {
        val key = engine.generateVaultKey()
        val encrypted = engine.encryptRecord("top-secret-synthetic", key, "v1", "rec-9", "entry")

        val tampered = encrypted.copy(ciphertext = encrypted.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() })
        assertThrows(VaultCryptoException::class.java) {
            engine.decryptRecord(tampered, key, "v1", "rec-9", "entry")
        }

        val tamperedTag = encrypted.copy(ciphertext = encrypted.ciphertext.copyOf().also {
            it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte()
        })
        assertThrows(VaultCryptoException::class.java) {
            engine.decryptRecord(tamperedTag, key, "v1", "rec-9", "entry")
        }
    }

    @Test
    fun `record substitution attack across different record IDs fails AAD authentication`() {
        val key = engine.generateVaultKey()
        val encryptedForA = engine.encryptRecord("secret-A", key, "vault-1", "record-A", "vault_entry")

        assertThrows(VaultCryptoException::class.java) {
            engine.decryptRecord(encryptedForA, key, "vault-1", "record-B", "vault_entry")
        }
        assertThrows(VaultCryptoException::class.java) {
            engine.decryptRecord(encryptedForA, key, "vault-2", "record-A", "vault_entry")
        }
        assertThrows(VaultCryptoException::class.java) {
            engine.decryptRecord(encryptedForA, key, "vault-1", "record-A", "totp_account")
        }
    }

    @Test
    fun `HKDF subkey derivation provides strict domain separation`() {
        val vek = engine.generateVaultKey()
        val recordsKey = engine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_RECORDS)
        val totpKey = engine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_TOTP)
        val auditKey = engine.deriveSubkey(vek, VaultCryptoEngine.DOMAIN_AUDIT)

        assertFalse(recordsKey.contentEquals(totpKey))
        assertFalse(recordsKey.contentEquals(auditKey))
        assertFalse(totpKey.contentEquals(auditKey))
        assertFalse(recordsKey.contentEquals(vek))
    }

    @Test
    fun `VEK wrap and unwrap rejects wrong master password`() {
        val salt = engine.generateSalt()
        val fastTestKdf = KdfConfig(memoryKiB = 1024, iterations = 2, parallelism = 1)
        val vek = engine.generateVaultKey()
        val correctKek = engine.deriveKek("Correct-Synthetic-Passphrase-99".toCharArray(), salt, fastTestKdf, enforceProductionBounds = false)
        val wrongKek = engine.deriveKek("Wrong-Synthetic-Passphrase-00".toCharArray(), salt, fastTestKdf, enforceProductionBounds = false)

        val wrapped = engine.wrapVaultKey(vek, correctKek, "vault-primary")
        val unwrapped = engine.unwrapVaultKey(wrapped, correctKek, "vault-primary")
        assertArrayEquals(vek, unwrapped)

        assertThrows(VaultCryptoException::class.java) {
            engine.unwrapVaultKey(wrapped, wrongKek, "vault-primary")
        }
    }

    @Test
    fun `production KDF bounds reject weak parameters and oversized DoS parameters`() {
        val weakConfig = KdfConfig(memoryKiB = 512, iterations = 1, parallelism = 1)
        assertThrows(IllegalArgumentException::class.java) { weakConfig.validateForProduction() }

        val dosConfig = KdfConfig(memoryKiB = 1_048_576, iterations = 4, parallelism = 2)
        assertThrows(IllegalArgumentException::class.java) { dosConfig.validateForProduction() }

        val validConfig = KdfConfig(memoryKiB = 32_768, iterations = 3, parallelism = 1)
        validConfig.validateForProduction()
        assertNotEquals(0, validConfig.memoryKiB)
    }
}
