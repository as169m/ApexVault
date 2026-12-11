package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.EnvironmentType
import com.example.core.model.PasswordHealthReport
import com.example.core.model.VaultEntry
import com.example.core.model.VaultEntryType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors

@Composable
fun DeveloperAndHealthScreen(
    initialTab: Int = 0,
    entries: List<VaultEntry>,
    healthReport: PasswordHealthReport,
    onEntryClick: (VaultEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddDevEntry: () -> Unit,
    onCopyTemplate: (label: String, value: String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var envFilter by remember { mutableStateOf<EnvironmentType?>(null) }

    val devEntries = remember(entries, envFilter) {
        entries.filter { entry ->
            !entry.isTrashed &&
                entry.type.isDeveloperType &&
                (envFilter == null || entry.environment == envFilter)
        }
    }
    val envVarEntries = remember(devEntries) {
        devEntries.filter { it.type == VaultEntryType.ENV_VARIABLE }
    }
    val apex = LocalApexColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = if (selectedTab == 0) "Developer Vault" else "Password Health",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (selectedTab == 0) {
                        "API keys, SSH servers, DB strings, JWTs & .env templates"
                    } else {
                        "100% local offline vault hygiene analysis"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Developer Vault (${entries.count { !it.isTrashed && it.type.isDeveloperType }})") },
                    modifier = Modifier.testTag("tab_developer_vault")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Password Health (${healthReport.totalIssues})") },
                    modifier = Modifier.testTag("tab_password_health")
                )
            }
        }

        if (selectedTab == 0) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = envFilter == null,
                            onClick = { envFilter = null },
                            label = { Text("All Envs") }
                        )
                    }
                    items(
                        listOf(
                            EnvironmentType.PRODUCTION,
                            EnvironmentType.STAGING,
                            EnvironmentType.DEVELOPMENT,
                            EnvironmentType.LOCAL
                        )
                    ) { env ->
                        FilterChip(
                            selected = envFilter == env,
                            onClick = { envFilter = if (envFilter == env) null else env },
                            label = { Text(env.label) }
                        )
                    }
                }
            }

            if (envVarEntries.isNotEmpty()) {
                item {
                    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Redacted .env.example Export", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Copies variable keys with safe placeholders (never commit plaintext .env to Git).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val template = buildRedactedEnvTemplate(envVarEntries)
                                    onCopyTemplate(".env.example Template", template)
                                }
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy")
                            }
                        }
                    }
                }
            }

            if (devEntries.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Terminal,
                        title = "No Developer Secrets Yet",
                        subtitle = "Store API keys, JWTs, SSH connections, database credentials, certificates, and .env configs with Production guards.",
                        action = {
                            Button(onClick = onAddDevEntry) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Developer Secret")
                            }
                        }
                    )
                }
            } else {
                items(devEntries, key = { it.id }) { entry ->
                    VaultEntryRowCard(
                        entry = entry,
                        onClick = { onEntryClick(entry) },
                        onToggleFavorite = { onToggleFavorite(entry.id) }
                    )
                }
            }
        } else {
            // Password Health Summary
            item {
                VaultSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (healthReport.totalIssues == 0) apex.securityGreen.copy(alpha = 0.5f) else apex.warningAmber.copy(alpha = 0.5f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (healthReport.totalIssues == 0) Icons.Filled.CheckCircle else Icons.Filled.HealthAndSafety,
                            contentDescription = null,
                            tint = if (healthReport.totalIssues == 0) apex.securityGreen else apex.warningAmber
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (healthReport.totalIssues == 0) {
                                    "No Local Hygiene Warnings Detected"
                                } else {
                                    "${healthReport.totalIssues} Credentials Require Review"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Analyzed ${healthReport.totalAnalyzed} active secrets offline. No password data ever leaves this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (healthReport.reusedEntries.isNotEmpty()) {
                item {
                    HealthIssueSection(
                        title = "Reused Passwords (${healthReport.reusedEntries.size})",
                        subtitle = "Sharing one password across services amplifies breach impact.",
                        badgeColor = apex.dangerRed,
                        items = healthReport.reusedEntries,
                        onEntryClick = onEntryClick
                    )
                }
            }
            if (healthReport.weakEntries.isNotEmpty()) {
                item {
                    HealthIssueSection(
                        title = "Weak Passwords (${healthReport.weakEntries.size})",
                        subtitle = "Short, common, or predictable passwords should be replaced via Generator.",
                        badgeColor = apex.warningAmber,
                        items = healthReport.weakEntries,
                        onEntryClick = onEntryClick
                    )
                }
            }
            if (healthReport.insecureHttpEntries.isNotEmpty()) {
                item {
                    HealthIssueSection(
                        title = "Insecure HTTP URLs (${healthReport.insecureHttpEntries.size})",
                        subtitle = "Upgrade saved URLs to HTTPS where supported.",
                        badgeColor = apex.warningAmber,
                        items = healthReport.insecureHttpEntries,
                        onEntryClick = onEntryClick
                    )
                }
            }
            if (healthReport.missing2FaLogins.isNotEmpty()) {
                item {
                    HealthIssueSection(
                        title = "Logins Without 2FA Configured (${healthReport.missing2FaLogins.size})",
                        subtitle = "Enable TOTP/passkey 2FA on critical accounts.",
                        badgeColor = MaterialTheme.colorScheme.primary,
                        items = healthReport.missing2FaLogins,
                        onEntryClick = onEntryClick
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthIssueSection(
    title: String,
    subtitle: String,
    badgeColor: androidx.compose.ui.graphics.Color,
    items: List<VaultEntry>,
    onEntryClick: (VaultEntry) -> Unit
) {
    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = badgeColor)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = badgeColor)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { entry ->
                VaultSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    onClick = { onEntryClick(entry) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = entry.username.ifBlank { entry.url.ifBlank { entry.type.displayName } },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(text = "Review", color = badgeColor)
                    }
                }
            }
        }
    }
}

private fun buildRedactedEnvTemplate(entries: List<VaultEntry>): String {
    val lines = mutableListOf("# Generated by Apex Vault (.env.example — secrets redacted)")
    entries.forEach { entry ->
        lines.add("# ${entry.title} (${entry.environment.label})")
        entry.secret.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val key = trimmed.substring(0, eqIdx).trim()
                    lines.add("$key=REPLACE_ME")
                } else {
                    lines.add("$trimmed=REPLACE_ME")
                }
            }
        }
    }
    return lines.joinToString("\n")
}
