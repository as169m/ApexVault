package com.example.core.crypto

import com.example.core.model.AuthenticatorAccount
import com.example.core.model.OtpAlgorithm
import com.example.core.model.OtpType
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/**
 * Pure, offline RFC 4226 (HOTP) and RFC 6238 (TOTP) authenticator engine.
 */
object TotpHotpEngine {
    private const val MAX_OTPAUTH_URI_LENGTH = 2048
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generateHotp(
        secretBytes: ByteArray,
        counter: Long,
        digits: Int = 6,
        algorithm: OtpAlgorithm = OtpAlgorithm.SHA1
    ): String {
        require(secretBytes.isNotEmpty()) { "OTP secret must not be empty" }
        require(digits in 6..8) { "OTP digits must be between 6 and 8" }
        require(counter >= 0L) { "HOTP counter must be non-negative" }

        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(algorithm.hmacName)
        mac.init(SecretKeySpec(secretBytes, algorithm.hmacName))
        val hmac = mac.doFinal(counterBytes)

        val offset = hmac.last().toInt() and 0x0F
        val binary =
            ((hmac[offset].toInt() and 0x7F) shl 24) or
                ((hmac[offset + 1].toInt() and 0xFF) shl 16) or
                ((hmac[offset + 2].toInt() and 0xFF) shl 8) or
                (hmac[offset + 3].toInt() and 0xFF)

        val modulus = 10.0.pow(digits).toInt()
        val otp = binary % modulus
        return otp.toString().padStart(digits, '0')
    }

    fun generateTotp(
        secretBytes: ByteArray,
        epochSeconds: Long,
        periodSeconds: Int = 30,
        digits: Int = 6,
        algorithm: OtpAlgorithm = OtpAlgorithm.SHA1
    ): String {
        require(periodSeconds in 15..300) { "TOTP period must be between 15 and 300 seconds" }
        val timeStep = Math.floorDiv(epochSeconds, periodSeconds.toLong())
        return generateHotp(
            secretBytes = secretBytes,
            counter = timeStep,
            digits = digits,
            algorithm = algorithm
        )
    }

    fun generateCodeForAccount(
        account: AuthenticatorAccount,
        epochSeconds: Long = System.currentTimeMillis() / 1000L
    ): String {
        val secretBytes = decodeBase32(account.secretBase32)
        return try {
            when (account.type) {
                OtpType.TOTP -> generateTotp(
                    secretBytes = secretBytes,
                    epochSeconds = epochSeconds,
                    periodSeconds = account.periodSeconds,
                    digits = account.digits,
                    algorithm = account.algorithm
                )
                OtpType.HOTP -> generateHotp(
                    secretBytes = secretBytes,
                    counter = account.counter,
                    digits = account.digits,
                    algorithm = account.algorithm
                )
            }
        } finally {
            secretBytes.wipe()
        }
    }

    fun remainingSeconds(
        periodSeconds: Int = 30,
        epochSeconds: Long = System.currentTimeMillis() / 1000L
    ): Int {
        val safePeriod = periodSeconds.coerceAtLeast(1)
        val elapsed = Math.floorMod(epochSeconds, safePeriod.toLong()).toInt()
        return safePeriod - elapsed
    }

    fun formatOtpCode(code: String): String {
        return when (code.length) {
            6 -> "${code.substring(0, 3)} ${code.substring(3, 6)}"
            8 -> "${code.substring(0, 4)} ${code.substring(4, 8)}"
            else -> code
        }
    }

    /**
     * Strict RFC 4648 Base32 decoder (case-insensitive, ignores spaces/hyphens/padding).
     */
    fun decodeBase32(input: String): ByteArray {
        val cleaned = input.uppercase()
            .replace(" ", "")
            .replace("-", "")
            .trimEnd('=')

        require(cleaned.isNotEmpty()) { "Base32 secret is empty" }

        val output = ByteArray((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var index = 0

        for (char in cleaned) {
            val value = BASE32_ALPHABET.indexOf(char)
            require(value >= 0) { "Invalid Base32 character: '$char'" }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                output[index++] = ((buffer shr (bitsLeft - 8)) and 0xFF).toByte()
                bitsLeft -= 8
            }
        }
        require(index > 0) { "Base32 secret decoded to 0 bytes" }
        return if (index == output.size) output else output.copyOf(index)
    }

    fun isValidBase32(input: String): Boolean {
        return try {
            decodeBase32(input)
            true
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /**
     * Parses and strictly validates an otpauth://totp/ or otpauth://hotp/ URI.
     */
    fun parseOtpAuthUri(rawUri: String): AuthenticatorAccount {
        val trimmed = rawUri.trim()
        require(trimmed.length <= MAX_OTPAUTH_URI_LENGTH) {
            "otpauth URI exceeds safe maximum length"
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            throw IllegalArgumentException("Malformed otpauth URI", e)
        }
        require(uri.scheme?.equals("otpauth", ignoreCase = true) == true) {
            "URI scheme must be otpauth://"
        }
        val otpType = when (uri.host?.lowercase()) {
            "totp" -> OtpType.TOTP
            "hotp" -> OtpType.HOTP
            else -> throw IllegalArgumentException("Unsupported OTP type: ${uri.host}")
        }

        val rawLabel = uri.rawPath?.removePrefix("/")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing account label in otpauth URI")
        val decodedLabel = URLDecoder.decode(rawLabel, "UTF-8")

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val rawSecret = params["secret"]?.trim()
            ?: throw IllegalArgumentException("Missing secret parameter")
        // Validate Base32 immediately
        val decoded = decodeBase32(rawSecret)
        decoded.wipe()

        val labelParts = decodedLabel.split(":", limit = 2)
        val labelIssuer = if (labelParts.size == 2) labelParts[0].trim() else ""
        val accountName = if (labelParts.size == 2) labelParts[1].trim() else decodedLabel.trim()
        val issuer = params["issuer"]?.trim().takeUnless { it.isNullOrBlank() }
            ?: labelIssuer.ifBlank { "Authenticator" }

        val algorithm = when (params["algorithm"]?.uppercase()) {
            null, "", "SHA1" -> OtpAlgorithm.SHA1
            "SHA256" -> OtpAlgorithm.SHA256
            "SHA512" -> OtpAlgorithm.SHA512
            else -> throw IllegalArgumentException("Unsupported algorithm: ${params["algorithm"]}")
        }

        val digits = params["digits"]?.toIntOrNull() ?: 6
        require(digits in 6..8) { "Unsupported digit count: $digits" }

        val period = params["period"]?.toIntOrNull() ?: 30
        require(period in 15..300) { "Unsupported TOTP period: $period" }

        val counter = params["counter"]?.toLongOrNull() ?: 0L
        require(counter >= 0L) { "HOTP counter must be non-negative" }

        return AuthenticatorAccount(
            issuer = issuer,
            accountName = accountName.ifBlank { issuer },
            secretBase32 = rawSecret.uppercase().replace(" ", "").replace("-", ""),
            type = otpType,
            algorithm = algorithm,
            digits = digits,
            periodSeconds = period,
            counter = counter
        )
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in rawQuery.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase()
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[key] = value
            }
        }
        return map
    }
}
