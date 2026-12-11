package com.example.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultConfigDao {
    @Query("SELECT * FROM vault_config WHERE vaultId = :vaultId LIMIT 1")
    suspend fun getConfig(vaultId: String): VaultConfigEntity?

    @Query("SELECT * FROM vault_config WHERE vaultId = :vaultId LIMIT 1")
    fun observeConfig(vaultId: String): Flow<VaultConfigEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: VaultConfigEntity)

    @Query("UPDATE vault_config SET failedAttempts = :attempts, lockoutUntilMillis = :lockoutUntil WHERE vaultId = :vaultId")
    suspend fun updateFailureState(vaultId: String, attempts: Int, lockoutUntil: Long)

    @Query("UPDATE vault_config SET lastBackupAtMillis = :timestamp WHERE vaultId = :vaultId")
    suspend fun updateLastBackup(vaultId: String, timestamp: Long)

    @Query("UPDATE vault_config SET lastBackupVerifiedAtMillis = :timestamp WHERE vaultId = :vaultId")
    suspend fun updateLastBackupVerified(vaultId: String, timestamp: Long)
}

@Dao
interface EncryptedEntryDao {
    @Query("SELECT * FROM encrypted_entries WHERE vaultId = :vaultId ORDER BY updatedAtMillis DESC")
    suspend fun getAllForVault(vaultId: String): List<EncryptedEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EncryptedEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<EncryptedEntryEntity>)

    @Query("DELETE FROM encrypted_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM encrypted_entries WHERE vaultId = :vaultId AND isTrashed = 1")
    suspend fun deleteAllTrashed(vaultId: String)

    @Query("DELETE FROM encrypted_entries WHERE vaultId = :vaultId")
    suspend fun deleteAllForVault(vaultId: String)
}

@Dao
interface EncryptedFolderDao {
    @Query("SELECT * FROM encrypted_folders WHERE vaultId = :vaultId ORDER BY createdAtMillis ASC")
    suspend fun getAllForVault(vaultId: String): List<EncryptedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EncryptedFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<EncryptedFolderEntity>)

    @Query("DELETE FROM encrypted_folders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM encrypted_folders WHERE vaultId = :vaultId")
    suspend fun deleteAllForVault(vaultId: String)
}

@Dao
interface EncryptedTotpDao {
    @Query("SELECT * FROM encrypted_totp_accounts WHERE vaultId = :vaultId ORDER BY isFavorite DESC, createdAtMillis ASC")
    suspend fun getAllForVault(vaultId: String): List<EncryptedTotpEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EncryptedTotpEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<EncryptedTotpEntity>)

    @Query("DELETE FROM encrypted_totp_accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM encrypted_totp_accounts WHERE vaultId = :vaultId")
    suspend fun deleteAllForVault(vaultId: String)
}

@Dao
interface EncryptedAuditDao {
    @Query("SELECT * FROM encrypted_audit_events WHERE vaultId = :vaultId ORDER BY timestampMillis DESC LIMIT 200")
    suspend fun getRecentForVault(vaultId: String): List<EncryptedAuditEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EncryptedAuditEventEntity)

    @Query("DELETE FROM encrypted_audit_events WHERE vaultId = :vaultId")
    suspend fun clearAll(vaultId: String)
}

@Dao
interface EncryptedPasswordHistoryDao {
    @Query("SELECT * FROM encrypted_password_history WHERE vaultId = :vaultId AND entryId = :entryId ORDER BY replacedAtMillis DESC LIMIT 20")
    suspend fun getForEntry(vaultId: String, entryId: String): List<EncryptedPasswordHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EncryptedPasswordHistoryEntity)

    @Query("DELETE FROM encrypted_password_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM encrypted_password_history WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}

@Database(
    entities = [
        VaultConfigEntity::class,
        EncryptedEntryEntity::class,
        EncryptedFolderEntity::class,
        EncryptedTotpEntity::class,
        EncryptedAuditEventEntity::class,
        EncryptedPasswordHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ApexVaultDatabase : RoomDatabase() {
    abstract fun vaultConfigDao(): VaultConfigDao
    abstract fun entryDao(): EncryptedEntryDao
    abstract fun folderDao(): EncryptedFolderDao
    abstract fun totpDao(): EncryptedTotpDao
    abstract fun auditDao(): EncryptedAuditDao
    abstract fun passwordHistoryDao(): EncryptedPasswordHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: ApexVaultDatabase? = null

        fun getInstance(context: Context): ApexVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexVaultDatabase::class.java,
                    "apex_vault_encrypted.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
