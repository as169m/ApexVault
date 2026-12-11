package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vault_config")
data class VaultConfigEntity(
    @PrimaryKey val vaultId: String,
    val kdfAlgorithm: String,
    val kdfVersion: Int,
    val kdfMemoryKiB: Int,
    val kdfIterations: Int,
    val kdfParallelism: Int,
    val salt: ByteArray,
    val wrappedVekNonce: ByteArray,
    val wrappedVekCiphertext: ByteArray,
    val keyVersion: Int = 1,
    val formatVersion: Int = 1,
    val biometricEnabled: Boolean = false,
    val biometricWrappedVekIv: ByteArray? = null,
    val biometricWrappedVekCiphertext: ByteArray? = null,
    val passwordHint: String? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastBackupAtMillis: Long? = null,
    val lastBackupVerifiedAtMillis: Long? = null
)

@Entity(tableName = "encrypted_entries")
data class EncryptedEntryEntity(
    @PrimaryKey val id: String,
    val vaultId: String,
    val entryType: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int,
    val formatVersion: Int,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
    val updatedAtMillis: Long
)

@Entity(tableName = "encrypted_folders")
data class EncryptedFolderEntity(
    @PrimaryKey val id: String,
    val vaultId: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int,
    val formatVersion: Int,
    val createdAtMillis: Long
)

@Entity(tableName = "encrypted_totp_accounts")
data class EncryptedTotpEntity(
    @PrimaryKey val id: String,
    val vaultId: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int,
    val formatVersion: Int,
    val isFavorite: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "encrypted_audit_events")
data class EncryptedAuditEventEntity(
    @PrimaryKey val id: String,
    val vaultId: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int,
    val formatVersion: Int,
    val timestampMillis: Long
)

@Entity(tableName = "encrypted_password_history")
data class EncryptedPasswordHistoryEntity(
    @PrimaryKey val id: String,
    val vaultId: String,
    val entryId: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val keyVersion: Int,
    val formatVersion: Int,
    val replacedAtMillis: Long
)
