package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.crypto.BackupVerificationResult
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.database.VaultConfigEntity
import com.example.core.datastore.VaultPreferences
import com.example.core.model.AppThemePreset
import com.example.core.model.AuditEvent
import com.example.core.model.KdfProfile
import com.example.core.security.DeviceSecurityReport
import com.example.ui.components.StatusPill
import com.example.ui.components.StrengthMeterBar
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors
import com.example.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsAndSecurityScreen(
    preferences: VaultPreferences,
    vaultConfig: VaultConfigEntity?,
    diagnostics: DeviceSecurityReport,
    auditEvents: List<AuditEvent>,
    lastVerification: BackupVerificationResult?,
    onEnableBiometric: () -> Unit,
    onDisableBiometric: () -> Unit,
    onSetAutoLockSeconds: (Int) -> Unit,
    onSetLockOnBackground: (Boolean) -> Unit,
    onSetClipboardSeconds: (Int) -> Unit,
    onSetScreenPrivacy: (Boolean) -> Unit,
    onSetTheme: (AppThemePreset) -> Unit,
    onChangeMasterPassword: (current: String, newPw: String, profile: KdfProfile, hint: String?, onDone: (Result<Unit>) -> Unit) -> Unit,
    onExportBackup: (password: String, profile: KdfProfile, onReady: (Result<String>) -> Unit) -> Unit,
    onVerifyBackup: (rawContainer: String, password: String) -> Unit,
    onRestoreBackup: (rawContainer: String, password: String, replace: Boolean, onDone: (Result<Int>) -> Unit) -> Unit,
    onLockVault: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val apex = LocalApexColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()) }

    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var pendingBackupTextToWrite by remember { mutableStateOf<String?>(null) }

    var pendingRestoreContainer by remember { mutableStateOf<String?>(null) }
    var restoreModeVerifyOnly by remember { mutableStateOf(false) }
    var showAuditDialog by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val content = pendingBackupTextToWrite
        pendingBackupTextToWrite = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onToast("Verified .apexvault backup saved successfully")
            }.onFailure {
                onToast("Failed to write backup file: ${it.message}")
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    pendingRestoreContainer = text
                } else {
                    onToast("Selected backup file is empty")
                }
            }.onFailure {
                onToast("Could not read backup file: ${it.message}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Security Center",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Cryptography, Biometrics, Backups & Diagnostics",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onLockVault, modifier = Modifier.testTag("settings_lock_button")) {
                    Icon(Icons.Filled.Lock, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lock")
                }
            }
        }

        // Security Center Live Diagnostics Card (factual, zero synthetic scores)
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Vault & Hardware Diagnostics", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))

                DiagnosticRow("Encryption", "AES-256-GCM + HKDF-SHA256 (Format v${vaultConfig?.formatVersion ?: 1})")
                DiagnosticRow(
                    "Argon2id KDF",
                    if (vaultConfig != null) {
                        "${vaultConfig.kdfMemoryKiB / 1024} MiB · ${vaultConfig.kdfIterations} passes · p=${vaultConfig.kdfParallelism}"
                    } else "Not initialized"
                )
                DiagnosticRow("Keystore", diagnostics.keystore.securityLevelLabel)
                DiagnosticRow("Biometrics", diagnostics.biometricStatusText)
                DiagnosticRow("Network Isolation", "Offline-only build (NO INTERNET permission)")
                DiagnosticRow(
                    "Last Verified Backup",
                    vaultConfig?.lastBackupVerifiedAtMillis?.let { dateFmt.format(Date(it)) } ?: "Never verified"
                )
                DiagnosticRow("Runtime", diagnostics.androidVersionLabel)

                if (diagnostics.rootIndicatorsFound || diagnostics.isDebuggableBuild) {
                    Spacer(modifier = Modifier.height(10.dp))
                    VaultSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = apex.warningAmber.copy(alpha = 0.6f),
                        containerColor = apex.warningAmber.copy(alpha = 0.08f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = apex.warningAmber)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = buildString {
                                    if (diagnostics.rootIndicatorsFound) append("Advisory: Root indicators detected. ")
                                    if (diagnostics.isDebuggableBuild) append("Debuggable build active. ")
                                    append("Device integrity checks are advisory only and cannot protect against compromised OS kernels.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = apex.warningAmber
                            )
                        }
                    }
                }
            }
        }

        // Authentication & Screen / Clipboard Controls
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Authentication & Privacy", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))

                val bioEnabled = vaultConfig?.biometricEnabled == true
                SettingsSwitchRow(
                    title = "Hardware Biometric Unlock",
                    subtitle = if (diagnostics.strongBiometricAvailable) {
                        "Wraps VEK using Android Keystore CryptoObject (invalidated on enrollment change)"
                    } else diagnostics.biometricStatusText,
                    checked = bioEnabled,
                    enabled = diagnostics.strongBiometricAvailable || bioEnabled,
                    onCheckedChange = { enable ->
                        if (enable) onEnableBiometric() else onDisableBiometric()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = apex.borderSubtle)

                SettingsSwitchRow(
                    title = "Screen Privacy (FLAG_SECURE)",
                    subtitle = "Blocks screenshots and hides vault content in Android Recents previews",
                    checked = preferences.screenPrivacyEnabled,
                    onCheckedChange = onSetScreenPrivacy
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = apex.borderSubtle)

                SettingsSwitchRow(
                    title = "Lock on Background",
                    subtitle = "Evaluates lock policy whenever Apex Vault leaves foreground",
                    checked = preferences.lockOnBackground,
                    onCheckedChange = onSetLockOnBackground
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Auto-Lock Timeout", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        listOf(
                            0 to "Immediate",
                            30 to "30s",
                            60 to "1m",
                            300 to "5m",
                            600 to "10m",
                            900 to "15m",
                            1800 to "30m"
                        )
                    ) { (sec, label) ->
                        FilterChip(
                            selected = preferences.autoLockTimeoutSeconds == sec,
                            onClick = { onSetAutoLockSeconds(sec) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Sensitive Clipboard Clear Timeout", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(10, 15, 30, 60)) { sec ->
                        FilterChip(
                            selected = preferences.clipboardTimeoutSeconds == sec,
                            onClick = { onSetClipboardSeconds(sec) },
                            label = { Text("${sec}s") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_master_password_button")
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Change Master Passphrase")
                }
            }
        }

        // Autofill Service Setup Card
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Android Autofill Service", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = if (diagnostics.autofillEnabledForApex) "ACTIVE" else "INACTIVE",
                        color = if (diagnostics.autofillEnabledForApex) apex.securityGreen else apex.warningAmber
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Uses genuine Android AutofillService with strict host & package verification (never uses Accessibility Services).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                onToast("Open Android Settings → Passwords & Autofill to select Apex Vault")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Configure System Autofill Provider")
                    }
                }
            }
        }

        // Portable Encrypted Backups (.apexvault)
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Portable Encrypted Backups (.apexvault)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Backups use an independent Argon2id password-derived key + AES-256-GCM authenticated container, recoverable on another device without Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lastVerification != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StatusPill(
                        text = if (lastVerification.valid) "VERIFIED: ${lastVerification.message}" else "FAILED: ${lastVerification.message}",
                        color = if (lastVerification.valid) apex.securityGreen else apex.dangerRed
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { showBackupExportDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_backup_button")
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export & Verify .apexvault Backup")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            restoreModeVerifyOnly = true
                            openBackupLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Verify File")
                    }
                    OutlinedButton(
                        onClick = {
                            restoreModeVerifyOnly = false
                            openBackupLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
            }
        }

        // Theme Gallery
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Theme Gallery", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppThemePreset.entries) { preset ->
                        FilterChip(
                            selected = preferences.themePreset == preset,
                            onClick = { onSetTheme(preset) },
                            label = { Text(preset.displayName) },
                            modifier = Modifier.testTag("theme_chip_${preset.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Sanitized Encrypted Security Audit History
        item {
            VaultSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { showAuditDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Security Audit History (${auditEvents.size})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Encrypted local event log · Never records secrets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text("View", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    // Change Master Password Dialog
    if (showChangePasswordDialog) {
        ChangeMasterPasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { curr, newPw, profile, hint, onDone ->
                onChangeMasterPassword(curr, newPw, profile, hint) { res ->
                    onDone(res)
                    if (res.isSuccess) showChangePasswordDialog = false
                }
            }
        )
    }

    // Export Backup Password Dialog
    if (showBackupExportDialog) {
        BackupExportDialog(
            onDismiss = { showBackupExportDialog = false },
            onConfirm = { pw, profile ->
                showBackupExportDialog = false
                onExportBackup(pw, profile) { res ->
                    res.onSuccess { container ->
                        pendingBackupTextToWrite = container
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        createBackupLauncher.launch("vault_backup_$stamp.apexvault")
                    }.onFailure { err ->
                        onToast("Backup failed: ${err.message}")
                    }
                }
            }
        )
    }

    // Verify / Restore Backup Password Dialog
    pendingRestoreContainer?.let { containerText ->
        BackupDecryptDialog(
            verifyOnly = restoreModeVerifyOnly,
            onDismiss = { pendingRestoreContainer = null },
            onSubmit = { pw, replace ->
                pendingRestoreContainer = null
                if (restoreModeVerifyOnly) {
                    onVerifyBackup(containerText, pw)
                } else {
                    onRestoreBackup(containerText, pw, replace) { res ->
                        res.onFailure { onToast("Restore failed: ${it.message}") }
                    }
                }
            }
        )
    }

    // Audit History Dialog
    if (showAuditDialog) {
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            title = { Text("Encrypted Security Audit Log") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Local audit events are encrypted inside the vault. Note: local logs are not tamper-proof on a rooted/compromised OS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = apex.borderSubtle)
                    LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(auditEvents, key = { it.id }) { event ->
                            Column {
                                Text(event.type.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(event.summary, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = dateFmt.format(Date(event.timestampMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f)
        )
        Text(
            text = value,
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.62f)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ChangeMasterPasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, KdfProfile, String?, (Result<Unit>) -> Unit) -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf(KdfProfile.STRONG) }
    var error by remember { mutableStateOf<String?>(null) }

    val strength = remember(newPw) { PasswordStrengthAnalyzer.analyze(newPw) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Master Passphrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Rewraps your Vault Encryption Key with a fresh Argon2id salt. Older exported backups remain encrypted under their original backup passwords.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; error = null },
                    label = { Text("Current Master Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it; error = null },
                    label = { Text("New Master Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth()
                )
                if (newPw.isNotEmpty()) StrengthMeterBar(result = strength)
                OutlinedTextField(
                    value = confirmPw,
                    onValueChange = { confirmPw = it },
                    label = { Text("Confirm New Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hint,
                    onValueChange = { hint = it },
                    label = { Text("Optional Hint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPw.length < 10) {
                        error = "New passphrase must be at least 10 characters."
                        return@Button
                    }
                    if (newPw != confirmPw) {
                        error = "New passphrases do not match."
                        return@Button
                    }
                    onSubmit(currentPw, newPw, profile, hint) { res ->
                        res.onFailure { error = it.message ?: "Verification failed" }
                    }
                },
                enabled = currentPw.isNotEmpty() && newPw.isNotEmpty()
            ) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BackupExportDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, KdfProfile) -> Unit
) {
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf(KdfProfile.STRONG) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Backup Passphrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose a strong passphrase for this portable .apexvault file. Apex Vault immediately verifies decryption before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Backup Passphrase (min 10 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("Confirm Backup Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pw, profile) },
                enabled = pw.length >= 10 && pw == confirm
            ) { Text("Create Backup") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BackupDecryptDialog(
    verifyOnly: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (password: String, replaceExisting: Boolean) -> Unit
) {
    var pw by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (verifyOnly) "Verify Backup Integrity" else "Restore .apexvault Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (verifyOnly) {
                        "Tests Argon2id key derivation, AES-256-GCM header authentication, and manifest decryption without modifying your active vault."
                    } else {
                        "Authenticates and decrypts the backup container before committing entries to your active vault."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Backup Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!verifyOnly) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                        Text("Replace existing entries (unchecked = merge)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(pw, replaceExisting) }, enabled = pw.isNotEmpty()) {
                Text(if (verifyOnly) "Verify" else "Restore")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
