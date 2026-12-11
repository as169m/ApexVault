package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.VaultEntry
import com.example.core.security.VaultSessionState
import com.example.ui.screens.AuthenticatorScreen
import com.example.ui.screens.DeveloperAndHealthScreen
import com.example.ui.screens.EntryDetailScreen
import com.example.ui.screens.EntryEditorScreen
import com.example.ui.screens.GeneratorScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsAndSecurityScreen
import com.example.ui.screens.UnlockScreen
import com.example.ui.screens.VaultDashboardScreen
import com.example.ui.theme.ApexVaultTheme
import com.example.ui.viewmodel.ApexVaultViewModel

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    VAULT("Vault", Icons.Filled.Lock, Icons.Outlined.Lock),
    AUTHENTICATOR("2FA", Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser),
    GENERATOR("Generator", Icons.Filled.Key, Icons.Outlined.Key),
    DEV_HEALTH("Dev & Health", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    SETTINGS("Security", Icons.Filled.Security, Icons.Outlined.Security)
}

class MainActivity : FragmentActivity() {
    private val viewModel: ApexVaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Default FLAG_SECURE immediately on launch until preferences dictate otherwise
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            LaunchedEffect(prefs.screenPrivacyEnabled) {
                if (prefs.screenPrivacyEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            ApexVaultTheme(preset = prefs.themePreset) {
                ApexVaultRootApp(
                    viewModel = viewModel,
                    onRequestBiometricUnlock = { launchBiometricUnlockPrompt() },
                    onRequestBiometricEnroll = { launchBiometricEnrollPrompt() }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun launchBiometricUnlockPrompt() {
        val config = viewModel.vaultConfig.value
        val iv = config?.biometricWrappedVekIv
        if (iv == null) {
            viewModel.showToast("Biometric key not configured. Use Master Passphrase.")
            return
        }
        val cipher = try {
            viewModel.keystoreManager.createDecryptCipher(iv)
        } catch (e: Exception) {
            if (viewModel.keystoreManager.isInvalidatedError(e)) {
                viewModel.disableBiometricUnlock()
                viewModel.showToast("Biometric enrollment changed. Unlock with Master Passphrase.")
            } else {
                viewModel.showToast(e.message ?: "Biometric cipher unavailable")
            }
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authedCipher = result.cryptoObject?.cipher
                    if (authedCipher != null) {
                        viewModel.unlockWithBiometricCipher(authedCipher)
                    } else {
                        viewModel.showToast("Hardware CryptoObject missing; use Master Passphrase")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        viewModel.showToast(errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(getString(R.string.biometric_prompt_negative))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }

    private fun launchBiometricEnrollPrompt() {
        val cipher = try {
            viewModel.keystoreManager.createEncryptCipher()
        } catch (e: Exception) {
            viewModel.showToast(e.message ?: "Hardware biometric key unavailable")
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authedCipher = result.cryptoObject?.cipher
                    if (authedCipher != null) {
                        viewModel.completeBiometricEnrollment(authedCipher)
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        viewModel.showToast(errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Enable Biometric Unlock")
            .setSubtitle("Bind your Vault Encryption Key to strong hardware biometrics")
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    }
}

@Composable
private fun ApexVaultRootApp(
    viewModel: ApexVaultViewModel,
    onRequestBiometricUnlock: () -> Unit,
    onRequestBiometricEnroll: () -> Unit
) {
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val clipboardBanner by viewModel.clipboardBanner.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val filteredEntries by viewModel.filteredEntries.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val authenticators by viewModel.authenticators.collectAsStateWithLifecycle()
    val auditEvents by viewModel.auditEvents.collectAsStateWithLifecycle()
    val healthReport by viewModel.passwordHealth.collectAsStateWithLifecycle()
    val vaultConfig by viewModel.vaultConfig.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterMode by viewModel.filterMode.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val selectedEntryHistory by viewModel.selectedEntryHistory.collectAsStateWithLifecycle()
    val lastVerification by viewModel.lastBackupVerification.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(clipboardBanner) {
        val msg = clipboardBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clipboardManager.dismissBanner()
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.VAULT) }
    var devHealthInitialTab by remember { mutableIntStateOf(0) }
    var activeDetailEntryId by remember { mutableStateOf<String?>(null) }
    var editingEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var isCreatingNewEntry by remember { mutableStateOf(false) }
    var prefilledSecret by remember { mutableStateOf("") }

    // Clear sensitive navigation state immediately whenever vault locks
    LaunchedEffect(sessionState) {
        if (sessionState !is VaultSessionState.Unlocked) {
            activeDetailEntryId = null
            editingEntry = null
            isCreatingNewEntry = false
            prefilledSecret = ""
        }
    }

    when (val state = sessionState) {
        is VaultSessionState.Uninitialized -> {
            OnboardingScreen(
                isCreating = false,
                errorMessage = authError,
                passwordGenerator = viewModel.passwordGenerator,
                onCreateVault = { pw, profile, hint ->
                    viewModel.createVault(pw, profile, hint)
                }
            )
        }

        is VaultSessionState.Locked,
        is VaultSessionState.Unlocking,
        is VaultSessionState.Locking,
        is VaultSessionState.ReauthenticationRequired,
        is VaultSessionState.RecoveryRequired,
        is VaultSessionState.Error -> {
            UnlockScreen(
                state = state,
                errorMessage = authError,
                onUnlockPassword = { pw -> viewModel.unlockWithMasterPassword(pw) },
                onUnlockBiometric = onRequestBiometricUnlock,
                onClearError = { viewModel.clearAuthError() }
            )
        }

        is VaultSessionState.Unlocked -> {
            val detailEntry = activeDetailEntryId?.let { id -> entries.firstOrNull { it.id == id } }

            if (isCreatingNewEntry || editingEntry != null) {
                EntryEditorScreen(
                    initialEntry = editingEntry,
                    prefilledSecret = prefilledSecret,
                    folders = folders,
                    passwordGenerator = viewModel.passwordGenerator,
                    onBack = {
                        isCreatingNewEntry = false
                        editingEntry = null
                        prefilledSecret = ""
                    },
                    onSave = { saved ->
                        viewModel.saveEntry(saved)
                        isCreatingNewEntry = false
                        editingEntry = null
                        prefilledSecret = ""
                        activeDetailEntryId = saved.id
                    }
                )
            } else if (detailEntry != null) {
                val folderName = detailEntry.folderId?.let { fId -> folders.firstOrNull { it.id == fId }?.name }
                EntryDetailScreen(
                    entry = detailEntry,
                    folderName = folderName,
                    passwordHistory = selectedEntryHistory,
                    onBack = { activeDetailEntryId = null },
                    onEdit = { editingEntry = detailEntry },
                    onToggleFavorite = { viewModel.toggleFavorite(detailEntry.id) },
                    onCopyField = { label, value -> viewModel.copySecret(label, value) },
                    onMoveToTrash = { viewModel.moveToTrash(detailEntry.id) },
                    onRestoreFromTrash = { viewModel.restoreFromTrash(detailEntry.id) },
                    onPermanentDelete = { viewModel.permanentlyDeleteEntry(detailEntry.id) },
                    onLoadHistory = { viewModel.loadPasswordHistory(detailEntry.id) }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useNavRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label, maxLines = 1) },
                                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useNavRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.statusBarsPadding()
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (currentTab) {
                                    MainTab.VAULT -> VaultDashboardScreen(
                                        allEntries = entries,
                                        filteredEntries = filteredEntries,
                                        folders = folders,
                                        authenticatorCount = authenticators.size,
                                        healthReport = healthReport,
                                        searchQuery = searchQuery,
                                        filterMode = filterMode,
                                        selectedFolderId = selectedFolderId,
                                        onSearchQueryChange = viewModel::setSearchQuery,
                                        onFilterModeChange = viewModel::setFilterMode,
                                        onSelectFolder = viewModel::setSelectedFolder,
                                        onCreateFolder = { name -> viewModel.saveFolder(name) },
                                        onDeleteFolder = viewModel::deleteFolder,
                                        onEntryClick = { entry -> activeDetailEntryId = entry.id },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onAddEntryClick = {
                                            prefilledSecret = ""
                                            editingEntry = null
                                            isCreatingNewEntry = true
                                        },
                                        onLockVault = viewModel::lockVault,
                                        onEmptyTrash = viewModel::emptyTrash,
                                        onNavigateToHealth = {
                                            devHealthInitialTab = 1
                                            currentTab = MainTab.DEV_HEALTH
                                        }
                                    )

                                    MainTab.AUTHENTICATOR -> AuthenticatorScreen(
                                        accounts = authenticators,
                                        hideOtpUntilTap = prefs.hideOtpUntilTap,
                                        onToggleHideOtp = viewModel::setHideOtpUntilTap,
                                        onAddAccount = viewModel::saveAuthenticator,
                                        onImportOtpAuthUri = viewModel::importOtpAuthUri,
                                        onIncrementHotp = viewModel::incrementHotp,
                                        onToggleFavorite = viewModel::toggleAuthenticatorFavorite,
                                        onDeleteAccount = viewModel::deleteAuthenticator,
                                        onCopyCode = { label, code -> viewModel.copySecret(label, code) }
                                    )

                                    MainTab.GENERATOR -> GeneratorScreen(
                                        generator = viewModel.passwordGenerator,
                                        onCopyGenerated = { label, value ->
                                            viewModel.copySecret(label, value, logAudit = false)
                                        },
                                        onSaveToVault = { secret ->
                                            prefilledSecret = secret
                                            editingEntry = null
                                            isCreatingNewEntry = true
                                        }
                                    )

                                    MainTab.DEV_HEALTH -> DeveloperAndHealthScreen(
                                        initialTab = devHealthInitialTab,
                                        entries = entries,
                                        healthReport = healthReport,
                                        onEntryClick = { entry -> activeDetailEntryId = entry.id },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onAddDevEntry = {
                                            prefilledSecret = ""
                                            editingEntry = null
                                            isCreatingNewEntry = true
                                        },
                                        onCopyTemplate = { label, value ->
                                            viewModel.copySecret(label, value, logAudit = false)
                                        }
                                    )

                                    MainTab.SETTINGS -> SettingsAndSecurityScreen(
                                        preferences = prefs,
                                        vaultConfig = vaultConfig,
                                        diagnostics = diagnostics,
                                        auditEvents = auditEvents,
                                        lastVerification = lastVerification,
                                        onEnableBiometric = onRequestBiometricEnroll,
                                        onDisableBiometric = viewModel::disableBiometricUnlock,
                                        onSetAutoLockSeconds = viewModel::setAutoLockTimeout,
                                        onSetLockOnBackground = viewModel::setLockOnBackground,
                                        onSetClipboardSeconds = viewModel::setClipboardTimeout,
                                        onSetScreenPrivacy = viewModel::setScreenPrivacy,
                                        onSetTheme = viewModel::setThemePreset,
                                        onChangeMasterPassword = viewModel::changeMasterPassword,
                                        onExportBackup = viewModel::createBackupContainer,
                                        onVerifyBackup = viewModel::verifyBackup,
                                        onRestoreBackup = viewModel::restoreBackup,
                                        onLockVault = viewModel::lockVault,
                                        onToast = viewModel::showToast
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
