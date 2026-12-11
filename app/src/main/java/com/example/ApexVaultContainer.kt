package com.example

import android.content.Context
import com.example.core.crypto.KeystoreManager
import com.example.core.crypto.PasswordGeneratorEngine
import com.example.core.crypto.VaultBackupEngine
import com.example.core.crypto.VaultCryptoEngine
import com.example.core.database.ApexVaultDatabase
import com.example.core.datastore.PreferencesRepository
import com.example.core.security.DeviceSecurityDiagnostics
import com.example.core.security.SecureClipboardManager
import com.example.core.security.VaultRepository
import com.example.core.security.VaultSessionManager

/**
 * Clean constructor-injection service locator shared in-process across MainActivity
 * and ApexAutofillService so session locks immediately invalidate all credential access.
 */
class ApexVaultContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: ApexVaultDatabase = ApexVaultDatabase.getInstance(appContext)
    val cryptoEngine: VaultCryptoEngine = VaultCryptoEngine()
    val keystoreManager: KeystoreManager = KeystoreManager()
    val backupEngine: VaultBackupEngine = VaultBackupEngine(cryptoEngine)
    val passwordGenerator: PasswordGeneratorEngine = PasswordGeneratorEngine()
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val clipboardManager: SecureClipboardManager = SecureClipboardManager(appContext)
    val diagnostics: DeviceSecurityDiagnostics = DeviceSecurityDiagnostics(appContext, keystoreManager)

    val sessionManager: VaultSessionManager = VaultSessionManager(
        configDao = database.vaultConfigDao(),
        cryptoEngine = cryptoEngine,
        keystoreManager = keystoreManager
    )

    val repository: VaultRepository = VaultRepository(
        database = database,
        sessionManager = sessionManager,
        cryptoEngine = cryptoEngine,
        backupEngine = backupEngine
    )

    companion object {
        @Volatile
        private var instance: ApexVaultContainer? = null

        fun get(context: Context): ApexVaultContainer {
            return instance ?: synchronized(this) {
                instance ?: ApexVaultContainer(context).also { instance = it }
            }
        }
    }
}
