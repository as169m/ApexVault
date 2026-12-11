package com.example

import com.example.core.crypto.TotpHotpEngine
import com.example.core.model.OtpAlgorithm
import com.example.core.model.OtpType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies official RFC 4226 (HOTP) and RFC 6238 (TOTP) test vectors, Base32 decoding,
 * and strict otpauth:// URI parsing & validation.
 */
class TotpHotpEngineTest {

    @Test
    fun `RFC 4226 Appendix D HOTP SHA-1 official test vectors match counters 0 through 9`() {
        val secret = "12345678901234567890".toByteArray(Charsets.US_ASCII)
        val expected = listOf(
            "755224", "287082", "359152", "969429", "338314",
            "254676", "287922", "162583", "399871", "520489"
        )
        expected.forEachIndexed { counter, expectedOtp ->
            val actual = TotpHotpEngine.generateHotp(
                secretBytes = secret,
                counter = counter.toLong(),
                digits = 6,
                algorithm = OtpAlgorithm.SHA1
            )
            assertEquals("Mismatch at HOTP counter $counter", expectedOtp, actual)
        }
    }

    @Test
    fun `RFC 6238 Appendix B TOTP SHA-1 SHA-256 SHA-512 8-digit test vectors match`() {
        val sha1Secret = "12345678901234567890".toByteArray(Charsets.US_ASCII)
        val sha256Secret = "12345678901234567890123456789012".toByteArray(Charsets.US_ASCII)
        val sha512Secret = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray(Charsets.US_ASCII)

        // T = 59s
        assertEquals("94287082", TotpHotpEngine.generateTotp(sha1Secret, 59L, 30, 8, OtpAlgorithm.SHA1))
        assertEquals("46119246", TotpHotpEngine.generateTotp(sha256Secret, 59L, 30, 8, OtpAlgorithm.SHA256))
        assertEquals("90693936", TotpHotpEngine.generateTotp(sha512Secret, 59L, 30, 8, OtpAlgorithm.SHA512))

        // T = 1111111109s (leading zero verification on SHA-1 -> 07081804)
        assertEquals("07081804", TotpHotpEngine.generateTotp(sha1Secret, 1111111109L, 30, 8, OtpAlgorithm.SHA1))
        assertEquals("68084774", TotpHotpEngine.generateTotp(sha256Secret, 1111111109L, 30, 8, OtpAlgorithm.SHA256))
        assertEquals("25091201", TotpHotpEngine.generateTotp(sha512Secret, 1111111109L, 30, 8, OtpAlgorithm.SHA512))

        // T = 1234567890s
        assertEquals("89005924", TotpHotpEngine.generateTotp(sha1Secret, 1234567890L, 30, 8, OtpAlgorithm.SHA1))
        assertEquals("91819424", TotpHotpEngine.generateTotp(sha256Secret, 1234567890L, 30, 8, OtpAlgorithm.SHA256))
        assertEquals("93441116", TotpHotpEngine.generateTotp(sha512Secret, 1234567890L, 30, 8, OtpAlgorithm.SHA512))
    }

    @Test
    fun `otpauth URI parser validates valid TOTP and HOTP URIs and rejects malicious inputs`() {
        val totp = TotpHotpEngine.parseOtpAuthUri(
            "otpauth://totp/GitHub:alice@example.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&algorithm=SHA256&digits=6&period=30"
        )
        assertEquals("GitHub", totp.issuer)
        assertEquals("alice@example.com", totp.accountName)
        assertEquals(OtpType.TOTP, totp.type)
        assertEquals(OtpAlgorithm.SHA256, totp.algorithm)
        assertEquals(6, totp.digits)

        val hotp = TotpHotpEngine.parseOtpAuthUri(
            "otpauth://hotp/CorpVPN:bob?secret=GEZDGNBVGY3TQOJQ&counter=7&digits=8"
        )
        assertEquals(OtpType.HOTP, hotp.type)
        assertEquals(7L, hotp.counter)
        assertEquals(8, hotp.digits)

        // Reject invalid schemes, non-Base32 secrets, and unsupported algorithms
        assertThrows(IllegalArgumentException::class.java) {
            TotpHotpEngine.parseOtpAuthUri("https://evil.example.com/phish?secret=JBSWY3DPEHPK3PXP")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TotpHotpEngine.parseOtpAuthUri("otpauth://totp/Test:u?secret=INVALID!1890")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TotpHotpEngine.parseOtpAuthUri("otpauth://totp/Test:u?secret=JBSWY3DPEHPK3PXP&algorithm=MD5")
        }

        assertTrue(TotpHotpEngine.isValidBase32("JBSW Y3DP EHPK 3PXP"))
        assertFalse(TotpHotpEngine.isValidBase32("1089"))
    }
}
