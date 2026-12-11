package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.crypto.PasswordGenerationConfig
import com.example.core.crypto.PasswordGeneratorEngine
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.model.CustomField
import com.example.core.model.CustomFieldType
import com.example.core.model.EnvironmentType
import com.example.core.model.PasswordHistoryItem
import com.example.core.model.VaultEntry
import com.example.core.model.VaultEntryType
import com.example.core.model.VaultFolder
import com.example.ui.components.EnvironmentBadge
import com.example.ui.components.SecretFieldRow
import com.example.ui.components.StatusPill
import com.example.ui.components.StrengthMeterBar
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors
import com.example.ui.theme.MonoCodeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entry: VaultEntry,
    folderName: String?,
    passwordHistory: List<PasswordHistoryItem>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyField: (label: String, value: String) -> Unit,
    onMoveToTrash: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onPermanentDelete: () -> Unit,
    onLoadHistory: () -> Unit
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(entry.id) { onLoadHistory() }

    var revealSecret by remember(entry.id) { mutableStateOf(false) }
    var revealSecondary by remember(entry.id) { mutableStateOf(false) }
    var showProductionConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showConnStringSecretConfirm by remember { mutableStateOf(false) }

    val apex = LocalApexColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(entry.title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (entry.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (entry.isFavorite) apex.warningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!entry.isTrashed) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("detail_edit_button")) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit Entry")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Badges header
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = entry.type.displayName, color = MaterialTheme.colorScheme.primary)
                    EnvironmentBadge(entry.environment)
                    if (folderName != null) {
                        StatusPill(text = folderName, color = apex.devPurple)
                    }
                    if (entry.isTrashed) {
                        StatusPill(text = "IN TRASH", color = apex.dangerRed)
                    }
                }
            }

            // Production safety banner
            if (entry.environment == EnvironmentType.PRODUCTION) {
                item {
                    VaultSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = apex.dangerRed.copy(alpha = 0.6f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = apex.dangerRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "PRODUCTION SECRET — Verify target host & environment before copying.",
                                style = MaterialTheme.typography.bodySmall,
                                color = apex.dangerRed
                            )
                        }
                    }
                }
            }

            // Core fields card
            item {
                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (entry.username.isNotBlank()) {
                            SecretFieldRow(
                                label = "Username",
                                value = entry.username,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("Username", entry.username) },
                                copyTestTag = "copy_username_button"
                            )
                        }
                        if (entry.email.isNotBlank()) {
                            SecretFieldRow(
                                label = "Email",
                                value = entry.email,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("Email", entry.email) },
                                copyTestTag = "copy_email_button"
                            )
                        }
                        if (entry.secret.isNotBlank()) {
                            val secretLabel = when (entry.type) {
                                VaultEntryType.API_KEY -> "API Key"
                                VaultEntryType.JWT_TOKEN -> "JWT Token"
                                VaultEntryType.SSH_CREDENTIAL -> "SSH Password / Private Key"
                                VaultEntryType.ENV_VARIABLE -> "Environment Variables"
                                VaultEntryType.PAYMENT_CARD -> "Card Number"
                                VaultEntryType.IDENTITY_DOCUMENT -> "Document Number"
                                VaultEntryType.SOFTWARE_LICENCE -> "Licence Key"
                                VaultEntryType.RECOVERY_CODES -> "Recovery Codes"
                                else -> "Password / Secret"
                            }
                            SecretFieldRow(
                                label = secretLabel,
                                value = entry.secret,
                                isSecret = true,
                                revealed = revealSecret,
                                onToggleReveal = {
                                    if (!revealSecret && entry.environment == EnvironmentType.PRODUCTION) {
                                        showProductionConfirm = true
                                    } else {
                                        revealSecret = !revealSecret
                                    }
                                },
                                onCopy = { onCopyField(secretLabel, entry.secret) },
                                copyTestTag = "copy_secret_button"
                            )
                            if (entry.type != VaultEntryType.SECURE_NOTE && entry.type != VaultEntryType.ENV_VARIABLE) {
                                StrengthMeterBar(result = PasswordStrengthAnalyzer.analyze(entry.secret))
                            }
                        }
                        if (entry.secondarySecret.isNotBlank()) {
                            SecretFieldRow(
                                label = "Secondary Secret / Passphrase",
                                value = entry.secondarySecret,
                                isSecret = true,
                                revealed = revealSecondary,
                                onToggleReveal = { revealSecondary = !revealSecondary },
                                onCopy = { onCopyField("Secondary Secret", entry.secondarySecret) },
                                copyTestTag = "copy_secondary_button"
                            )
                        }
                        if (entry.url.isNotBlank()) {
                            SecretFieldRow(
                                label = "Website / Endpoint URL",
                                value = entry.url,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("URL", entry.url) },
                                copyTestTag = "copy_url_button"
                            )
                        }
                        if (entry.packageName.isNotBlank()) {
                            SecretFieldRow(
                                label = "Android Package Association",
                                value = entry.packageName,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("Package", entry.packageName) },
                                copyTestTag = "copy_package_button"
                            )
                        }
                        if (entry.host.isNotBlank()) {
                            val hostPort = if (entry.port.isNotBlank()) "${entry.host}:${entry.port}" else entry.host
                            SecretFieldRow(
                                label = "Host / Port",
                                value = hostPort,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("Host", hostPort) },
                                copyTestTag = "copy_host_button"
                            )
                        }
                        if (entry.databaseName.isNotBlank()) {
                            SecretFieldRow(
                                label = "Database Name",
                                value = entry.databaseName,
                                isSecret = false,
                                revealed = true,
                                onCopy = { onCopyField("Database", entry.databaseName) },
                                copyTestTag = "copy_db_button"
                            )
                        }
                    }
                }
            }

            // Database connection string helper (redacted by default!)
            if (entry.type == VaultEntryType.DATABASE_CONNECTION && entry.host.isNotBlank()) {
                item {
                    val port = entry.port.ifBlank { "5432" }
                    val user = entry.username.ifBlank { "user" }
                    val db = entry.databaseName.ifBlank { "appdb" }
                    val redactedUrl = "postgresql://$user:<REDACTED>@${entry.host}:$port/$db?sslmode=require"
                    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Connection String (Redacted)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = redactedUrl,
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onCopyField("Redacted Connection URL", redactedUrl) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copy Redacted")
                            }
                            Button(
                                onClick = { showConnStringSecretConfirm = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copy w/ Secret")
                            }
                        }
                    }
                }
            }

            // Custom fields
            if (entry.customFields.isNotEmpty()) {
                item {
                    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Custom Fields",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            entry.customFields.forEach { field ->
                                var fieldRevealed by remember(field.id) { mutableStateOf(field.type != CustomFieldType.HIDDEN) }
                                SecretFieldRow(
                                    label = field.name,
                                    value = field.value,
                                    isSecret = field.type == CustomFieldType.HIDDEN,
                                    revealed = fieldRevealed,
                                    onToggleReveal = if (field.type == CustomFieldType.HIDDEN) {
                                        { fieldRevealed = !fieldRevealed }
                                    } else null,
                                    onCopy = { onCopyField(field.name, field.value) },
                                    copyTestTag = "copy_custom_${field.id}"
                                )
                            }
                        }
                    }
                }
            }

            // Notes
            if (entry.notes.isNotBlank()) {
                item {
                    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Encrypted Notes",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { onCopyField("Notes", entry.notes) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy notes")
                            }
                        }
                        Text(
                            text = entry.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Encrypted Password History
            if (passwordHistory.isNotEmpty()) {
                item {
                    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Password History (${passwordHistory.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            TextButton(onClick = { showHistory = !showHistory }) {
                                Text(if (showHistory) "Hide" else "Reveal")
                            }
                        }
                        if (showHistory) {
                            Spacer(modifier = Modifier.height(8.dp))
                            passwordHistory.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.previousSecret, style = MonoCodeStyle)
                                        Text(
                                            text = dateFmt.format(Date(item.replacedAtMillis)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onCopyField("Previous Password", item.previousSecret) }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy previous password")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Metadata + Trash/Delete actions
            item {
                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Updated ${dateFmt.format(Date(entry.updatedAtMillis))} · AES-256-GCM AAD Bound",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (entry.isTrashed) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onRestoreFromTrash()
                                    onBack()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.RestoreFromTrash, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore")
                            }
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = apex.dangerRed)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete Forever", color = apex.dangerRed)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onMoveToTrash()
                                onBack()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("move_to_trash_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = apex.dangerRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Move to Encrypted Trash", color = apex.dangerRed)
                        }
                    }
                }
            }
        }
    }

    if (showProductionConfirm) {
        AlertDialog(
            onDismissRequest = { showProductionConfirm = false },
            title = { Text("Reveal Production Secret?") },
            text = { Text("Confirm your screen is private before revealing a Production credential.") },
            confirmButton = {
                Button(onClick = {
                    revealSecret = true
                    showProductionConfirm = false
                }) { Text("Reveal") }
            },
            dismissButton = {
                TextButton(onClick = { showProductionConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showConnStringSecretConfirm) {
        AlertDialog(
            onDismissRequest = { showConnStringSecretConfirm = false },
            title = { Text("Copy Full Connection String?") },
            text = { Text("This places the unredacted database password on the sensitive clipboard.") },
            confirmButton = {
                Button(onClick = {
                    val port = entry.port.ifBlank { "5432" }
                    val user = entry.username.ifBlank { "user" }
                    val db = entry.databaseName.ifBlank { "appdb" }
                    val full = "postgresql://$user:${entry.secret}@${entry.host}:$port/$db?sslmode=require"
                    onCopyField("DB Connection String", full)
                    showConnStringSecretConfirm = false
                }) { Text("Copy Secret") }
            },
            dismissButton = {
                TextButton(onClick = { showConnStringSecretConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Permanently Delete Entry?") },
            text = { Text("This cannot be undone in the active vault. Previous external backups are unaffected.") },
            confirmButton = {
                Button(onClick = {
                    onPermanentDelete()
                    showDeleteConfirm = false
                    onBack()
                }) { Text("Delete Forever") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    initialEntry: VaultEntry?,
    prefilledSecret: String = "",
    folders: List<VaultFolder>,
    passwordGenerator: PasswordGeneratorEngine,
    onBack: () -> Unit,
    onSave: (VaultEntry) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedType by remember { mutableStateOf(initialEntry?.type ?: VaultEntryType.WEBSITE_LOGIN) }
    var title by remember { mutableStateOf(initialEntry?.title ?: "") }
    var username by remember { mutableStateOf(initialEntry?.username ?: "") }
    var email by remember { mutableStateOf(initialEntry?.email ?: "") }
    var secret by remember { mutableStateOf(initialEntry?.secret ?: prefilledSecret) }
    var secondarySecret by remember { mutableStateOf(initialEntry?.secondarySecret ?: "") }
    var url by remember { mutableStateOf(initialEntry?.url ?: "") }
    var packageName by remember { mutableStateOf(initialEntry?.packageName ?: "") }
    var host by remember { mutableStateOf(initialEntry?.host ?: "") }
    var port by remember { mutableStateOf(initialEntry?.port ?: "") }
    var databaseName by remember { mutableStateOf(initialEntry?.databaseName ?: "") }
    var environment by remember { mutableStateOf(initialEntry?.environment ?: EnvironmentType.NONE) }
    var project by remember { mutableStateOf(initialEntry?.project ?: "") }
    var selectedFolderId by remember { mutableStateOf(initialEntry?.folderId) }
    var tagsText by remember { mutableStateOf(initialEntry?.tags?.joinToString(", ") ?: "") }
    var notes by remember { mutableStateOf(initialEntry?.notes ?: "") }
    var hasLinked2Fa by remember { mutableStateOf(initialEntry?.hasLinked2Fa ?: false) }
    var showSecret by remember { mutableStateOf(false) }

    val customFields = remember {
        mutableStateListOf<CustomField>().apply {
            initialEntry?.customFields?.let { addAll(it) }
        }
    }
    var newCustomName by remember { mutableStateOf("") }
    var newCustomValue by remember { mutableStateOf("") }
    var newCustomHidden by remember { mutableStateOf(false) }

    val apex = LocalApexColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (initialEntry == null) "New Encrypted Entry" else "Edit Entry") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val entry = (initialEntry ?: VaultEntry(title = title.trim())).copy(
                                type = selectedType,
                                title = title.trim(),
                                username = username.trim(),
                                email = email.trim(),
                                secret = secret,
                                secondarySecret = secondarySecret,
                                url = url.trim(),
                                packageName = packageName.trim(),
                                host = host.trim(),
                                port = port.trim(),
                                databaseName = databaseName.trim(),
                                environment = environment,
                                project = project.trim(),
                                folderId = selectedFolderId,
                                tags = tags,
                                notes = notes,
                                customFields = customFields.toList(),
                                hasLinked2Fa = hasLinked2Fa
                            )
                            onSave(entry)
                        },
                        enabled = title.isNotBlank(),
                        modifier = Modifier.testTag("save_entry_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Entry type selector
            item {
                Text("Entry Type", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VaultEntryType.entries) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.displayName) }
                        )
                    }
                }
            }

            if (selectedType == VaultEntryType.PAYMENT_CARD) {
                item {
                    VaultSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = apex.warningAmber.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "Security Recommendation: Avoid storing CVV codes, card PINs, or banking OTPs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = apex.warningAmber
                        )
                    }
                }
            }

            item {
                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Title *") },
                            placeholder = { Text("e.g. GitHub Production, AWS Root, Stripe API") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("entry_title_input")
                        )

                        if (selectedType != VaultEntryType.SECURE_NOTE) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Username / Client ID / Key Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("entry_username_input")
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it },
                                label = {
                                    Text(
                                        when (selectedType) {
                                            VaultEntryType.API_KEY -> "API Key / Secret"
                                            VaultEntryType.ENV_VARIABLE -> "KEY=VALUE lines"
                                            VaultEntryType.SSH_CREDENTIAL -> "SSH Password or Private Key"
                                            VaultEntryType.PAYMENT_CARD -> "Card Number"
                                            else -> "Password / Secret"
                                        }
                                    )
                                },
                                singleLine = selectedType != VaultEntryType.ENV_VARIABLE &&
                                    selectedType != VaultEntryType.SSH_CREDENTIAL &&
                                    selectedType != VaultEntryType.RECOVERY_CODES,
                                maxLines = 6,
                                visualTransformation = if (showSecret || selectedType == VaultEntryType.ENV_VARIABLE) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    autoCorrectEnabled = false
                                ),
                                trailingIcon = {
                                    Row {
                                        IconButton(
                                            onClick = {
                                                secret = passwordGenerator.generatePassword(
                                                    PasswordGenerationConfig(length = 24)
                                                )
                                                showSecret = true
                                            },
                                            modifier = Modifier.testTag("inline_generate_password_button")
                                        ) {
                                            Icon(Icons.Filled.Casino, contentDescription = "Generate strong password")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("entry_secret_input")
                            )
                            if (secret.isNotBlank() && selectedType != VaultEntryType.ENV_VARIABLE) {
                                StrengthMeterBar(result = PasswordStrengthAnalyzer.analyze(secret))
                            }
                            OutlinedTextField(
                                value = url,
                                onValueChange = { url = it },
                                label = { Text("Website URL / Base Endpoint") },
                                placeholder = { Text("https://example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (selectedType == VaultEntryType.ANDROID_APP_LOGIN || selectedType == VaultEntryType.WEBSITE_LOGIN) {
                                OutlinedTextField(
                                    value = packageName,
                                    onValueChange = { packageName = it },
                                    label = { Text("Android Package Name (for Autofill)") },
                                    placeholder = { Text("com.vendor.app") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (selectedType.isDeveloperType) {
                            OutlinedTextField(
                                value = host,
                                onValueChange = { host = it },
                                label = { Text("Host / Server IP") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = port,
                                    onValueChange = { port = it },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = databaseName,
                                    onValueChange = { databaseName = it },
                                    label = { Text("DB / Project") },
                                    singleLine = true,
                                    modifier = Modifier.weight(2f)
                                )
                            }
                            OutlinedTextField(
                                value = secondarySecret,
                                onValueChange = { secondarySecret = it },
                                label = { Text("Passphrase / Client Secret (optional)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(if (selectedType == VaultEntryType.SECURE_NOTE) "Secure Note Content" else "Notes") },
                            minLines = 3,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Environment & Organization
            item {
                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Environment Classification", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EnvironmentType.entries) { env ->
                            FilterChip(
                                selected = environment == env,
                                onClick = { environment = env },
                                label = { Text(env.label) }
                            )
                        }
                    }

                    if (folders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Folder", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedFolderId == null,
                                    onClick = { selectedFolderId = null },
                                    label = { Text("None") }
                                )
                            }
                            items(folders, key = { it.id }) { folder ->
                                FilterChip(
                                    selected = selectedFolderId == folder.id,
                                    onClick = { selectedFolderId = folder.id },
                                    label = { Text(folder.name) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = tagsText,
                        onValueChange = { tagsText = it },
                        label = { Text("Tags (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = hasLinked2Fa, onCheckedChange = { hasLinked2Fa = it })
                        Text(
                            text = "Account has 2FA / Authenticator enabled",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Custom Fields builder
            item {
                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Custom Fields (${customFields.size})", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    customFields.forEachIndexed { idx, field ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(field.name, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = if (field.type == CustomFieldType.HIDDEN) "••••••••" else field.value,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { customFields.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove custom field")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newCustomName,
                            onValueChange = { newCustomName = it },
                            label = { Text("Field Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = newCustomValue,
                            onValueChange = { newCustomValue = it },
                            label = { Text("Value") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = newCustomHidden, onCheckedChange = { newCustomHidden = it })
                            Text("Mask value", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(
                            onClick = {
                                if (newCustomName.isNotBlank() && newCustomValue.isNotBlank()) {
                                    customFields.add(
                                        CustomField(
                                            name = newCustomName.trim(),
                                            value = newCustomValue.trim(),
                                            type = if (newCustomHidden) CustomFieldType.HIDDEN else CustomFieldType.TEXT
                                        )
                                    )
                                    newCustomName = ""
                                    newCustomValue = ""
                                    newCustomHidden = false
                                }
                            },
                            enabled = newCustomName.isNotBlank() && newCustomValue.isNotBlank()
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Field")
                        }
                    }
                }
            }
        }
    }
}
