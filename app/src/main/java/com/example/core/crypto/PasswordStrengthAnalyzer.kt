package com.example.core.crypto

import com.example.core.model.PasswordHealthReport
import com.example.core.model.PasswordStrengthResult
import com.example.core.model.VaultEntry
import com.example.core.model.VaultEntryType
import kotlin.math.log2

/**
 * Fully offline, local password strength and vault health analyzer.
 * Plaintext passwords never leave the device.
 */
object PasswordStrengthAnalyzer {
    private val COMMON_PASSWORDS = setOf(
        "password", "123456", "12345678", "123456789", "qwerty", "abc123",
        "password1", "admin", "letmein", "welcome", "monkey", "dragon",
        "master", "1234567890", "iloveyou", "trustno1", "sunshine", "princess",
        "football", "shadow", "qwerty123", "apexvault", "changeme", "root", "test1234"
    )

    private val SEQUENCES = listOf(
        "abcdefghijklmnopqrstuvwxyz",
        "01234567890",
        "qwertyuiop",
        "asdfghjkl",
        "zxcvbnm"
    )

    fun analyze(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                score = 0,
                label = "Very Weak",
                estimatedEntropyBits = 0.0,
                suggestions = listOf("Enter a passphrase of at least 14 characters or 4+ random words.")
            )
        }

        val lower = password.lowercase()
        val suggestions = mutableListOf<String>()

        var pool = 0
        val hasLower = password.any { it.isLowerCase() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }

        if (hasLower) pool += 26
        if (hasUpper) pool += 26
        if (hasDigit) pool += 10
        if (hasSymbol) pool += 32
        if (pool == 0) pool = 26

        var effectiveEntropy = password.length * log2(pool.toDouble())

        // Penalize common passwords
        val isCommon = lower in COMMON_PASSWORDS || COMMON_PASSWORDS.any { it.length >= 6 && lower.contains(it) }
        if (isCommon) {
            effectiveEntropy *= 0.25
            suggestions.add("Avoid common or predictable dictionary words.")
        }

        // Penalize repeated characters (e.g., "aaaa")
        val uniqueRatio = password.toSet().size.toDouble() / password.length.toDouble()
        if (password.length >= 4 && uniqueRatio < 0.45) {
            effectiveEntropy *= 0.55
            suggestions.add("Reduce repeated characters.")
        }

        // Penalize keyboard/alphabetical sequences
        val hasSequence = SEQUENCES.any { seq ->
            (0..seq.length - 4).any { i ->
                val chunk = seq.substring(i, i + 4)
                lower.contains(chunk) || lower.contains(chunk.reversed())
            }
        }
        if (hasSequence) {
            effectiveEntropy -= 16.0
            suggestions.add("Avoid sequential letters, numbers, or keyboard patterns.")
        }

        if (password.length < 12) {
            suggestions.add("Increase length to at least 14–16 characters or use a multi-word passphrase.")
        }
        if (!hasUpper || !hasLower || !hasDigit) {
            if (password.length < 18) {
                suggestions.add("Mix uppercase, lowercase, digits, or add extra passphrase words.")
            }
        }

        val boundedEntropy = effectiveEntropy.coerceAtLeast(0.0)
        val score = when {
            isCommon || password.length < 8 || boundedEntropy < 32.0 -> 0
            boundedEntropy < 48.0 -> 1
            boundedEntropy < 66.0 -> 2
            boundedEntropy < 88.0 -> 3
            else -> 4
        }

        val label = when (score) {
            0 -> "Very Weak"
            1 -> "Weak"
            2 -> "Fair"
            3 -> "Strong"
            else -> "Very Strong"
        }

        return PasswordStrengthResult(
            score = score,
            label = label,
            estimatedEntropyBits = boundedEntropy,
            suggestions = suggestions.distinct()
        )
    }

    fun analyzeVaultHealth(
        entries: List<VaultEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): PasswordHealthReport {
        val active = entries.filter { !it.isTrashed }
        val secretBearing = active.filter {
            it.type != VaultEntryType.SECURE_NOTE &&
                it.type != VaultEntryType.IDENTITY_DOCUMENT &&
                it.type != VaultEntryType.RECOVERY_CODES
        }

        val weakEntries = mutableListOf<VaultEntry>()
        val missingSecretEntries = mutableListOf<VaultEntry>()
        val insecureHttpEntries = mutableListOf<VaultEntry>()
        val expiringEntries = mutableListOf<VaultEntry>()
        val missing2FaLogins = mutableListOf<VaultEntry>()

        val secretGroups = mutableMapOf<String, MutableList<VaultEntry>>()
        val thirtyDaysMillis = 30L * 24L * 60L * 60L * 1000L

        for (entry in secretBearing) {
            if (entry.secret.isBlank()) {
                missingSecretEntries.add(entry)
            } else {
                val strength = analyze(entry.secret)
                if (strength.score <= 1) {
                    weakEntries.add(entry)
                }
                secretGroups.getOrPut(entry.secret) { mutableListOf() }.add(entry)
            }

            if (entry.url.trim().lowercase().startsWith("http://")) {
                insecureHttpEntries.add(entry)
            }

            val expiry = entry.expiresAtMillis
            if (expiry != null && expiry - nowMillis <= thirtyDaysMillis) {
                expiringEntries.add(entry)
            }

            if ((entry.type == VaultEntryType.WEBSITE_LOGIN || entry.type == VaultEntryType.EMAIL_ACCOUNT) &&
                !entry.hasLinked2Fa
            ) {
                missing2FaLogins.add(entry)
            }
        }

        val reusedEntries = secretGroups.values
            .filter { it.size > 1 }
            .flatten()
            .distinctBy { it.id }

        return PasswordHealthReport(
            totalAnalyzed = secretBearing.size,
            weakEntries = weakEntries,
            reusedEntries = reusedEntries,
            missingSecretEntries = missingSecretEntries,
            insecureHttpEntries = insecureHttpEntries,
            expiringEntries = expiringEntries,
            missing2FaLogins = missing2FaLogins
        )
    }
}
