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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.core.crypto.TotpHotpEngine
import com.example.core.model.AuthenticatorAccount
import com.example.core.model.OtpAlgorithm
import com.example.core.model.OtpType
import com.example.ui.components.CircularOtpCountdown
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors
import com.example.ui.theme.MonoOtpStyle
import kotlinx.coroutines.delay

@Composable
fun AuthenticatorScreen(
    accounts: List<AuthenticatorAccount>,
    hideOtpUntilTap: Boolean,
    onToggleHideOtp: (Boolean) -> Unit,
    onAddAccount: (AuthenticatorAccount, (Result<Unit>) -> Unit) -> Unit,
    onImportOtpAuthUri: (String, (Result<AuthenticatorAccount>) -> Unit) -> Unit,
    onIncrementHotp: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onCopyCode: (label: String, code: String) -> Unit
) {
    // Single shared timing mechanism for all visible OTP entries
    var epochSeconds by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    LaunchedEffect(Unit) {
        while (true) {
            epochSeconds = System.currentTimeMillis() / 1000L
            val nextTickDelay = 1000L - (System.currentTimeMillis() % 1000L)
            delay(nextTickDelay.coerceAtLeast(100L))
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val revealedMap = remember { mutableStateMapOf<String, Boolean>() }
    var accountPendingDelete by remember { mutableStateOf<AuthenticatorAccount?>(null) }

    val filtered = remember(accounts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        accounts.filter { acc ->
            q.isEmpty() || acc.issuer.lowercase().contains(q) || acc.accountName.lowercase().contains(q)
        }
    }

    val apex = LocalApexColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_authenticator_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Authenticator Account")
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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Authenticator",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Offline RFC 6238 TOTP & RFC 4226 HOTP · Seeds Encrypted",
                            style = MaterialTheme.typography.bodySmall,
                            color = apex.securityGreen
                        )
                    }
                    IconButton(
                        onClick = { onToggleHideOtp(!hideOtpUntilTap) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_hide_otp_button")
                    ) {
                        Icon(
                            imageVector = if (hideOtpUntilTap) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle hide OTP codes until tapped",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter issuer or account…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.VerifiedUser,
                        title = "No 2FA Accounts Yet",
                        subtitle = "Enroll accounts offline via Base32 secret or paste an otpauth://totp/ or otpauth://hotp/ URI.",
                        action = {
                            Button(onClick = { showAddDialog = true }) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add 2FA Account")
                            }
                        }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { account ->
                    val code = remember(account, if (account.type == OtpType.TOTP) epochSeconds / account.periodSeconds else account.counter) {
                        runCatching { TotpHotpEngine.generateCodeForAccount(account, epochSeconds) }
                            .getOrDefault("------")
                    }
                    val remaining = if (account.type == OtpType.TOTP) {
                        TotpHotpEngine.remainingSeconds(account.periodSeconds, epochSeconds)
                    } else 0
                    val isVisible = !hideOtpUntilTap || revealedMap[account.id] == true

                    AuthenticatorAccountCard(
                        account = account,
                        formattedCode = if (isVisible) TotpHotpEngine.formatOtpCode(code) else "••• •••",
                        remainingSeconds = remaining,
                        onCardTap = {
                            if (hideOtpUntilTap && !isVisible) {
                                revealedMap[account.id] = true
                            } else {
                                onCopyCode("${account.issuer} OTP", code)
                            }
                        },
                        onCopy = { onCopyCode("${account.issuer} OTP", code) },
                        onIncrementHotp = { onIncrementHotp(account.id) },
                        onToggleFavorite = { onToggleFavorite(account.id) },
                        onDelete = { accountPendingDelete = account }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddAuthenticatorDialog(
            onDismiss = { showAddDialog = false },
            onAddManual = { account, onResult ->
                onAddAccount(account) { res ->
                    onResult(res)
                    if (res.isSuccess) showAddDialog = false
                }
            },
            onImportUri = { uri, onResult ->
                onImportOtpAuthUri(uri) { res ->
                    onResult(res)
                    if (res.isSuccess) showAddDialog = false
                }
            }
        )
    }

    accountPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountPendingDelete = null },
            title = { Text("Remove ${target.issuer}?") },
            text = {
                Text("Make sure you have disabled 2FA on ${target.issuer} or saved a verified backup before deleting this seed.")
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteAccount(target.id)
                    accountPendingDelete = null
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { accountPendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AuthenticatorAccountCard(
    account: AuthenticatorAccount,
    formattedCode: String,
    remainingSeconds: Int,
    onCardTap: () -> Unit,
    onCopy: () -> Unit,
    onIncrementHotp: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val apex = LocalApexColors.current
    VaultSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("otp_card_${account.id}"),
        onClick = onCardTap
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = account.issuer.take(2).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = account.issuer,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(
                        text = "${account.type.name} · ${account.algorithm.label}",
                        color = if (account.type == OtpType.TOTP) MaterialTheme.colorScheme.primary else apex.devPurple
                    )
                }
                Text(
                    text = account.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (account.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite OTP",
                    tint = if (account.isFavorite) apex.warningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete OTP",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formattedCode,
                style = MonoOtpStyle,
                color = MaterialTheme.colorScheme.primary
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (account.type == OtpType.TOTP) {
                    CircularOtpCountdown(
                        remainingSeconds = remainingSeconds,
                        periodSeconds = account.periodSeconds
                    )
                } else {
                    TextButton(
                        onClick = onIncrementHotp,
                        modifier = Modifier.testTag("hotp_next_${account.id}")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Next #${account.counter}")
                    }
                }
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("copy_otp_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy OTP code",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun AddAuthenticatorDialog(
    onDismiss: () -> Unit,
    onAddManual: (AuthenticatorAccount, (Result<Unit>) -> Unit) -> Unit,
    onImportUri: (String, (Result<AuthenticatorAccount>) -> Unit) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var issuer by remember { mutableStateOf("") }
    var accountName by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var otpType by remember { mutableStateOf(OtpType.TOTP) }
    var algorithm by remember { mutableStateOf(OtpAlgorithm.SHA1) }
    var digits by remember { mutableIntStateOf(6) }
    var rawUri by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val uriPreview = remember(rawUri) {
        if (rawUri.isBlank()) null else runCatching { TotpHotpEngine.parseOtpAuthUri(rawUri) }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enroll 2FA Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0; errorText = null }, text = { Text("Manual") })
                    Tab(selected = tab == 1, onClick = { tab = 1; errorText = null }, text = { Text("otpauth:// URI") })
                }

                if (tab == 0) {
                    OutlinedTextField(
                        value = issuer,
                        onValueChange = { issuer = it },
                        label = { Text("Issuer *") },
                        placeholder = { Text("GitHub, AWS, Proton") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("otp_issuer_input")
                    )
                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Account Name *") },
                        placeholder = { Text("dev@company.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("otp_account_input")
                    )
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it; errorText = null },
                        label = { Text("Base32 Secret Key *") },
                        placeholder = { Text("JBSWY3DPEHPK3PXP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("otp_secret_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = otpType == OtpType.TOTP,
                            onClick = { otpType = OtpType.TOTP },
                            label = { Text("TOTP (30s)") }
                        )
                        FilterChip(
                            selected = otpType == OtpType.HOTP,
                            onClick = { otpType = OtpType.HOTP },
                            label = { Text("HOTP") }
                        )
                        FilterChip(
                            selected = digits == 8,
                            onClick = { digits = if (digits == 6) 8 else 6 },
                            label = { Text("$digits digits") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OtpAlgorithm.entries.forEach { alg ->
                            FilterChip(
                                selected = algorithm == alg,
                                onClick = { algorithm = alg },
                                label = { Text(alg.label) }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = rawUri,
                        onValueChange = { rawUri = it; errorText = null },
                        label = { Text("Paste otpauth:// URI") },
                        placeholder = { Text("otpauth://totp/GitHub:alice?secret=JBSWY3DPEHPK3PXP&issuer=GitHub") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("otp_uri_input")
                    )
                    if (uriPreview != null) {
                        Text(
                            text = "Preview: ${uriPreview.issuer} (${uriPreview.accountName}) · ${uriPreview.type} · ${uriPreview.digits} digits · ${uriPreview.algorithm.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalApexColors.current.securityGreen
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tab == 0) {
                        if (issuer.isBlank() || !TotpHotpEngine.isValidBase32(secret)) {
                            errorText = "Enter an issuer and a valid Base32 secret (A–Z, 2–7)."
                            return@Button
                        }
                        onAddManual(
                            AuthenticatorAccount(
                                issuer = issuer.trim(),
                                accountName = accountName.trim().ifBlank { issuer.trim() },
                                secretBase32 = secret.trim(),
                                type = otpType,
                                algorithm = algorithm,
                                digits = digits
                            )
                        ) { res ->
                            res.onFailure { errorText = it.message ?: "Invalid OTP secret" }
                        }
                    } else {
                        onImportUri(rawUri) { res ->
                            res.onFailure { errorText = it.message ?: "Invalid otpauth:// URI" }
                        }
                    }
                },
                modifier = Modifier.testTag("save_authenticator_button")
            ) {
                Text("Save 2FA")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
