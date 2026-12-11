package com.example.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class VaultEntryType(
    val displayName: String,
    val isDeveloperType: Boolean = false
) {
    WEBSITE_LOGIN("Website Login"),
    ANDROID_APP_LOGIN("Android App"),
    EMAIL_ACCOUNT("Email Account"),
    API_KEY("API Key", isDeveloperType = true),
    JWT_TOKEN("JWT Token", isDeveloperType = true),
    SSH_CREDENTIAL("SSH / Server", isDeveloperType = true),
    DATABASE_CONNECTION("Database", isDeveloperType = true),
    ENV_VARIABLE("Env Variables", isDeveloperType = true),
    CERTIFICATE("Certificate", isDeveloperType = true),
    SECURE_NOTE("Secure Note"),
    PAYMENT_CARD("Payment Card"),
    IDENTITY_DOCUMENT("Identity"),
    SOFTWARE_LICENCE("Licence", isDeveloperType = true),
    RECOVERY_CODES("Recovery Codes"),
    WIFI_CREDENTIALS("Wi-Fi"),
    CUSTOM("Custom Entry")
}

@Serializable
enum class EnvironmentType(val label: String) {
    NONE("General"),
    LOCAL("Local"),
    DEVELOPMENT("Dev"),
    STAGING("Staging"),
    PRODUCTION("Production")
}

@Serializable
enum class CustomFieldType(val label: String) {
    TEXT("Text"),
    HIDDEN("Hidden Secret"),
    URL("URL"),
    EMAIL("Email"),
    NUMBER("Number")
}

@Serializable
data class CustomField(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val value: String,
    val type: CustomFieldType = CustomFieldType.TEXT
)

@Serializable
data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val vaultId: String = DEFAULT_VAULT_ID,
    val type: VaultEntryType = VaultEntryType.WEBSITE_LOGIN,
    val title: String,
    val username: String = "",
    val email: String = "",
    val secret: String = "",
    val secondarySecret: String = "",
    val url: String = "",
    val packageName: String = "",
    val host: String = "",
    val port: String = "",
    val databaseName: String = "",
    val environment: EnvironmentType = EnvironmentType.NONE,
    val project: String = "",
    val folderId: String? = null,
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val customFields: List<CustomField> = emptyList(),
    val isFavorite: Boolean = false,
    val requireReauthToReveal: Boolean = false,
    val hasLinked2Fa: Boolean = false,
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val lastAccessedAtMillis: Long = System.currentTimeMillis(),
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long? = null
) {
    companion object {
        const val DEFAULT_VAULT_ID = "primary-vault"
    }
}

@Serializable
data class VaultFolder(
    val id: String = UUID.randomUUID().toString(),
    val vaultId: String = VaultEntry.DEFAULT_VAULT_ID,
    val name: String,
    val colorHex: String = "#00D9FF",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
enum class OtpType { TOTP, HOTP }

@Serializable
enum class OtpAlgorithm(val hmacName: String, val label: String) {
    SHA1("HmacSHA1", "SHA-1"),
    SHA256("HmacSHA256", "SHA-256"),
    SHA512("HmacSHA512", "SHA-512")
}

@Serializable
data class AuthenticatorAccount(
    val id: String = UUID.randomUUID().toString(),
    val vaultId: String = VaultEntry.DEFAULT_VAULT_ID,
    val issuer: String,
    val accountName: String,
    val secretBase32: String,
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Int = 30,
    val counter: Long = 0L,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class PasswordHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val entryId: String,
    val previousSecret: String,
    val replacedAtMillis: Long = System.currentTimeMillis(),
    val reason: String = "Updated password"
)

@Serializable
enum class AuditEventType(val label: String) {
    VAULT_CREATED("Vault Created"),
    VAULT_UNLOCKED("Vault Unlocked"),
    UNLOCK_FAILED("Failed Unlock Attempt"),
    VAULT_LOCKED("Vault Locked"),
    BIOMETRIC_ENABLED("Biometric Unlock Enabled"),
    BIOMETRIC_DISABLED("Biometric Unlock Disabled"),
    MASTER_PASSWORD_CHANGED("Master Password Changed"),
    ENTRY_CREATED("Entry Created"),
    ENTRY_UPDATED("Entry Updated"),
    ENTRY_TRASHED("Entry Moved to Trash"),
    ENTRY_RESTORED("Entry Restored"),
    ENTRY_DELETED("Entry Permanently Deleted"),
    SECRET_COPIED("Secret Copied to Clipboard"),
    SECRET_REVEALED("Secret Revealed"),
    OTP_ADDED("Authenticator Account Added"),
    OTP_DELETED("Authenticator Account Deleted"),
    BACKUP_EXPORTED("Encrypted Backup Exported"),
    BACKUP_VERIFIED("Backup Integrity Verified"),
    BACKUP_RESTORED("Encrypted Backup Restored"),
    AUTOFILL_MATCHED("Autofill Request Evaluated")
}

@Serializable
data class AuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val type: AuditEventType,
    val summary: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Serializable
enum class KdfProfile(
    val displayName: String,
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val description: String
) {
    STANDARD(
        displayName = "Standard",
        memoryKiB = 32_768,
        iterations = 3,
        parallelism = 1,
        description = "32 MiB · 3 passes · Fast mobile unlock"
    ),
    STRONG(
        displayName = "Strong (Recommended)",
        memoryKiB = 65_536,
        iterations = 3,
        parallelism = 2,
        description = "64 MiB · 3 passes · Balanced offline defense"
    ),
    MAXIMUM(
        displayName = "Maximum Protection",
        memoryKiB = 131_072,
        iterations = 4,
        parallelism = 2,
        description = "128 MiB · 4 passes · High resistance to brute-force"
    )
}

@Serializable
enum class AppThemePreset(val displayName: String, val isLight: Boolean = false) {
    APEX_CYBER_BLUE("Apex Cyber Blue"),
    MIDNIGHT_AMOLED("Midnight AMOLED"),
    MATRIX_GREEN("Matrix Green"),
    EMERALD_SECURITY("Emerald Security"),
    NORD_FROST("Nord Frost"),
    PROFESSIONAL_LIGHT("Professional Light", isLight = true)
}

data class PasswordStrengthResult(
    val score: Int, // 0..4
    val label: String,
    val estimatedEntropyBits: Double,
    val suggestions: List<String>
)

data class PasswordHealthReport(
    val totalAnalyzed: Int,
    val weakEntries: List<VaultEntry>,
    val reusedEntries: List<VaultEntry>,
    val missingSecretEntries: List<VaultEntry>,
    val insecureHttpEntries: List<VaultEntry>,
    val expiringEntries: List<VaultEntry>,
    val missing2FaLogins: List<VaultEntry>
) {
    val totalIssues: Int
        get() = weakEntries.size + reusedEntries.size + missingSecretEntries.size +
            insecureHttpEntries.size + expiringEntries.size
}
