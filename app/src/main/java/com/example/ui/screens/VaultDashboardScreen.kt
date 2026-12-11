package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.PasswordHealthReport
import com.example.core.model.VaultEntry
import com.example.core.model.VaultFolder
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EnvironmentBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.components.iconForEntryType
import com.example.ui.theme.LocalApexColors
import com.example.ui.viewmodel.VaultFilterMode

@Composable
fun VaultDashboardScreen(
    allEntries: List<VaultEntry>,
    filteredEntries: List<VaultEntry>,
    folders: List<VaultFolder>,
    authenticatorCount: Int,
    healthReport: PasswordHealthReport,
    searchQuery: String,
    filterMode: VaultFilterMode,
    selectedFolderId: String?,
    onSearchQueryChange: (String) -> Unit,
    onFilterModeChange: (VaultFilterMode) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onEntryClick: (VaultEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddEntryClick: () -> Unit,
    onLockVault: () -> Unit,
    onEmptyTrash: () -> Unit,
    onNavigateToHealth: () -> Unit
) {
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    val apex = LocalApexColors.current

    val activeCount = allEntries.count { !it.isTrashed }
    val devCount = allEntries.count { !it.isTrashed && it.type.isDeveloperType }
    val trashedCount = allEntries.count { it.isTrashed }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddEntryClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_entry_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Vault Entry")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with Lock Vault button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Apex Vault",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Offline Encrypted · $activeCount records unlocked",
                            style = MaterialTheme.typography.bodySmall,
                            color = apex.securityGreen
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { showCreateFolderDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_folder_button")
                        ) {
                            Icon(
                                Icons.Filled.CreateNewFolder,
                                contentDescription = "Create Folder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onLockVault,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("lock_vault_button")
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = "Lock Vault Now",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Compact Security & Count Metrics Row (zero secrets shown!)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardStatTile(
                        label = "Credentials",
                        value = activeCount.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = { onFilterModeChange(VaultFilterMode.ALL) }
                    )
                    DashboardStatTile(
                        label = "2FA Codes",
                        value = authenticatorCount.toString(),
                        accent = apex.securityGreen,
                        modifier = Modifier.weight(1f),
                        onClick = null
                    )
                    DashboardStatTile(
                        label = "Dev Secrets",
                        value = devCount.toString(),
                        accent = apex.devPurple,
                        modifier = Modifier.weight(1f),
                        onClick = { onFilterModeChange(VaultFilterMode.DEVELOPER) }
                    )
                    DashboardStatTile(
                        label = "Alerts",
                        value = healthReport.totalIssues.toString(),
                        accent = if (healthReport.totalIssues > 0) apex.warningAmber else apex.securityGreen,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToHealth
                    )
                }
            }

            // Local Memory-Only Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search titles, domains, users, tags…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )
            }

            // Category Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VaultFilterMode.entries) { mode ->
                        val suffix = if (mode == VaultFilterMode.TRASH && trashedCount > 0) " ($trashedCount)" else ""
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { onFilterModeChange(mode) },
                            label = { Text("${mode.label}$suffix") },
                            modifier = Modifier.testTag("filter_chip_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Folder Chips (when folders exist and not viewing Trash)
            if (folders.isNotEmpty() && filterMode != VaultFilterMode.TRASH) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedFolderId == null,
                                onClick = { onSelectFolder(null) },
                                label = { Text("All Folders") }
                            )
                        }
                        items(folders, key = { it.id }) { folder ->
                            FilterChip(
                                selected = selectedFolderId == folder.id,
                                onClick = {
                                    onSelectFolder(if (selectedFolderId == folder.id) null else folder.id)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                trailingIcon = if (selectedFolderId == folder.id) {
                                    {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Delete folder",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onDeleteFolder(folder.id) }
                                        )
                                    }
                                } else null,
                                label = { Text(folder.name) }
                            )
                        }
                    }
                }
            }

            // Trash action bar
            if (filterMode == VaultFilterMode.TRASH && trashedCount > 0) {
                item {
                    VaultSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = apex.dangerRed.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Encrypted Trash ($trashedCount)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = apex.dangerRed
                                )
                                Text(
                                    text = "Tap an entry to restore or permanently delete.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showEmptyTrashConfirm = true }) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = apex.dangerRed)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Empty", color = apex.dangerRed)
                            }
                        }
                    }
                }
            }

            // Entry Cards or Empty State
            if (filteredEntries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Lock,
                        title = if (searchQuery.isNotBlank()) "No matching entries" else "Your Vault is Ready",
                        subtitle = if (searchQuery.isNotBlank()) {
                            "Try another title, username, domain, or tag. Raw passwords are never indexed."
                        } else {
                            "Add website logins, API keys, SSH servers, database strings, or secure notes—encrypted locally with AES-256-GCM."
                        },
                        action = if (filterMode != VaultFilterMode.TRASH) {
                            {
                                Button(onClick = onAddEntryClick) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add First Entry")
                                }
                            }
                        } else null
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    VaultEntryRowCard(
                        entry = entry,
                        onClick = { onEntryClick(entry) },
                        onToggleFavorite = { onToggleFavorite(entry.id) }
                    )
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("New Encrypted Folder") },
            text = {
                Column {
                    Text(
                        text = "Folder names are encrypted inside the vault. Folders organize entries and do not create separate cryptographic boundaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(newFolderName)
                        newFolderName = ""
                        showCreateFolderDialog = false
                    },
                    enabled = newFolderName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("Permanently Empty Trash?") },
            text = {
                Text("This permanently deletes all trashed items from the active vault. Older external .apexvault backups are not automatically modified.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyTrash()
                        showEmptyTrashConfirm = false
                    }
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DashboardStatTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?
) {
    VaultSurfaceCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VaultEntryRowCard(
    entry: VaultEntry,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val apex = LocalApexColors.current
    val accent = if (entry.type.isDeveloperType) apex.devPurple else MaterialTheme.colorScheme.primary

    VaultSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_card_${entry.id}"),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForEntryType(entry.type),
                    contentDescription = entry.type.displayName,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    EnvironmentBadge(entry.environment)
                }
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = entry.username.ifBlank { entry.email }
                    .ifBlank { entry.host }
                    .ifBlank { entry.url }
                    .ifBlank { entry.type.displayName }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(text = entry.type.displayName, color = accent)
                    if (entry.hasLinked2Fa) {
                        StatusPill(text = "2FA", color = apex.securityGreen)
                    }
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (entry.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (entry.isFavorite) "Remove favorite" else "Add favorite",
                    tint = if (entry.isFavorite) apex.warningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
