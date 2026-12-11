package com.example

import com.example.core.crypto.KdfConfig
import com.example.core.crypto.PassphraseGenerationConfig
import com.example.core.crypto.PasswordGenerationConfig
import com.example.core.crypto.PasswordGeneratorEngine
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.crypto.VaultBackupEngine
import com.example.core.crypto.VaultCryptoException
import com.example.core.model.AuthenticatorAccount
import com.example.core.model.VaultEntry
import com.example.core.model.VaultEntryType
import com.example.core.model.VaultFolder
import com.example.providers.autofill.AutofillDomainMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies portable .apexvault backup authentication, tamper rejection, DoS KDF guards,
 * generator guarantees, local password health, and Autofill anti-phishing host matching.
 */
class VaultBackupAndSecurityTest {

    private val backupEngine = VaultBackupEngine()
    private val generator = PasswordGeneratorEngine()

    @Test
    fun `portable backup round-trip succeeds and rejects wrong password or modified header`() {
        val fastKdf = KdfConfig(memoryKiB = 1024, iterations = 2, parallelism = 1)
        val entries = listOf(
            VaultEntry(
                type = VaultEntryType.API_KEY,
                title = "Synthetic Payment Sandbox",
                username = "sandbox-key",
                secret = "apx_test_synthetic_value_9921"
            )
        )
        val folders = listOf(VaultFolder(name = "Development"))
        val totp = listOf(
            AuthenticatorAccount(
                issuer = "SyntheticGit",
                accountName = "dev@example.test",
                secretBase32 = "JBSWY3DPEHPK3PXP"
            )
        )

        val container = backupEngine.createEncryptedBackup(
            backupPassword = "Synthetic-Backup-Passphrase-2026".toCharArray(),
            entries = entries,
            folders = folders,
            authenticators = totp,
            kdfConfig = fastKdf,
            enforceProductionBounds = false
        )

        val verified = backupEngine.verifyBackup(
            rawContainer = container,
            backupPassword = "Synthetic-Backup-Passphrase-2026".toCharArray(),
            enforceProductionBounds = false
        )
        assertTrue(verified.valid)
        assertEquals(1, verified.entryCount)
        assertEquals(1, verified.authenticatorCount)

        // Wrong password fails cleanly
        val wrongResult = backupEngine.verifyBackup(
            rawContainer = container,
            backupPassword = "Wrong-Backup-Passphrase".toCharArray(),
            enforceProductionBounds = false
        )
        assertFalse(wrongResult.valid)

        // Tampered header (authenticated via AAD) is rejected
        val tamperedHeader = container.replace("\"kdfIterations\":2", "\"kdfIterations\":3")
        assertThrows(VaultCryptoException::class.java) {
            backupEngine.decryptAndValidateBackup(
                rawContainer = tamperedHeader,
                backupPassword = "Synthetic-Backup-Passphrase-2026".toCharArray(),
                enforceProductionBounds = false
            )
        }
    }

    @Test
    fun `malicious backup requesting excessive Argon2id memory is rejected`() {
        val maliciousContainer = """
            {
              "header": {
                "magic": "APEXVAULT",
                "formatVersion": 1,
                "kdfAlgorithm": "ARGON2ID",
                "kdfVersion": 19,
                "kdfMemoryKiB": 2097152,
                "kdfIterations": 3,
                "kdfParallelism": 2,
                "saltBase64": "AAAAAAAAAAAAAAAAAAAAAA==",
                "cipher": "AES-256-GCM"
              },
              "nonceBase64": "AAAAAAAAAAAAAAAA",
              "ciphertextBase64": "AAAA"
            }
        """.trimIndent()

        assertThrows(VaultCryptoException::class.java) {
            backupEngine.decryptAndValidateBackup(maliciousContainer, "any-pass".toCharArray())
        }
    }

    @Test
    fun `password generator obeys length, ambiguous exclusion, and strength classification`() {
        val pw = generator.generatePassword(
            PasswordGenerationConfig(length = 24, excludeAmbiguous = true)
        )
        assertEquals(24, pw.length)
        assertFalse(pw.any { it in "Il1O0oB8S5Z2" })

        val phrase = generator.generatePassphrase(PassphraseGenerationConfig(wordCount = 5))
        assertEquals(5, phrase.split("-").size)

        val weak = PasswordStrengthAnalyzer.analyze("password123")
        val strong = PasswordStrengthAnalyzer.analyze(pw)
        assertTrue("Expected weak score <= 1, got ${weak.score}", weak.score <= 1)
        assertTrue("Expected strong score >= 3, got ${strong.score}", strong.score >= 3)
    }

    @Test
    fun `autofill domain matcher blocks lookalike domains and matches verified host or package`() {
        val githubEntry = VaultEntry(
            title = "GitHub",
            url = "https://github.com/login",
            packageName = "com.github.android"
        )

        assertTrue(AutofillDomainMatcher.matches(githubEntry, null, "github.com"))
        assertTrue(AutofillDomainMatcher.matches(githubEntry, null, "api.github.com"))
        assertTrue(AutofillDomainMatcher.matches(githubEntry, "com.github.android", null))

        // Phishing lookalike domains MUST NOT match
        assertFalse(AutofillDomainMatcher.matches(githubEntry, null, "evil-github.com"))
        assertFalse(AutofillDomainMatcher.matches(githubEntry, null, "github.com.attacker.test"))
        assertFalse(AutofillDomainMatcher.matches(githubEntry, "com.evil.github", null))
    }
}
