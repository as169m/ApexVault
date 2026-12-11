package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.crypto.PassphraseGenerationConfig
import com.example.core.crypto.PasswordGeneratorEngine
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.model.KdfProfile
import com.example.ui.components.ApexShieldHero
import com.example.ui.components.StatusPill
import com.example.ui.components.StrengthMeterBar
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors

@Composable
fun OnboardingScreen(
    isCreating: Boolean,
    errorMessage: String?,
    passwordGenerator: PasswordGeneratorEngine,
    onCreateVault: (masterPassword: String, profile: KdfProfile, hint: String?) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var masterPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordHint by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedProfile by remember { mutableStateOf(KdfProfile.STRONG) }
    var recoveryAcknowledged by remember { mutableStateOf(false) }

    val strength = remember(masterPassword) { PasswordStrengthAnalyzer.analyze(masterPassword) }
    val passwordsMatch = masterPassword.isNotEmpty() && masterPassword == confirmPassword
    val canSubmit = !isCreating && masterPassword.length >= 10 && passwordsMatch && recoveryAcknowledged
    val apex = LocalApexColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (step == 0) {
                Spacer(modifier = Modifier.height(16.dp))
                ApexShieldHero(size = 96.dp)
                Spacer(modifier = Modifier.height(18.dp))
                StatusPill(text = "OFFLINE-FIRST · ZERO TELEMETRY", color = apex.securityGreen)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Apex Vault",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Encrypted password manager, offline TOTP/HOTP authenticator, and developer secrets vault.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))

                SecurityPillarCard(
                    icon = Icons.Filled.CloudOff,
                    title = "Strictly Offline by Design",
                    body = "Zero internet permission, zero cloud lock-in, zero trackers. Your encrypted vault stays on your device unless you export a portable .apexvault backup."
                )
                Spacer(modifier = Modifier.height(12.dp))
                SecurityPillarCard(
                    icon = Icons.Filled.EnhancedEncryption,
                    title = "Layered Argon2id + AES-256-GCM",
                    body = "Your master passphrase derives a Key Encryption Key via Argon2id to unwrap a random 256-bit Vault Key with HKDF-SHA256 domain separation."
                )
                Spacer(modifier = Modifier.height(12.dp))
                SecurityPillarCard(
                    icon = Icons.Filled.Shield,
                    title = "Credentials, 2FA & Dev Secrets",
                    body = "Manage logins, RFC 6238 TOTP & RFC 4226 HOTP codes, API keys, SSH keys, database strings, and local password health."
                )

                Spacer(modifier = Modifier.height(28.dp))
                Button(
                    onClick = { step = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_continue_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Create Encrypted Vault", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
                Spacer(modifier = Modifier.height(24.dp))
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Master Passphrase",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Spaces and Unicode characters are supported.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { step = 0 }) {
                        Text("Back")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = masterPassword,
                        onValueChange = { masterPassword = it },
                        label = { Text("Master Password / Passphrase") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("master_password_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    StrengthMeterBar(result = strength)

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val phrase = passwordGenerator.generatePassphrase(
                                PassphraseGenerationConfig(wordCount = 5, separator = "-", capitalizeWords = true, appendDigit = true)
                            )
                            masterPassword = phrase
                            confirmPassword = phrase
                            showPassword = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suggest_passphrase_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Memorable 5-Word Passphrase")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm Master Passphrase") },
                        singleLine = true,
                        isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                        supportingText = {
                            if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                                Text("Passphrases do not match")
                            } else if (masterPassword.isNotEmpty() && masterPassword.length < 10) {
                                Text("Use at least 10 characters (14+ recommended)")
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_master_password_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = passwordHint,
                        onValueChange = { passwordHint = it },
                        label = { Text("Optional Hint (stored unencrypted locally)") },
                        placeholder = { Text("Never put your password here") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Argon2id Key Derivation Profile",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KdfProfile.entries.forEach { profile ->
                        val selected = profile == selectedProfile
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { selectedProfile = profile },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else apex.borderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { selectedProfile = profile }
                                )
                                Column(modifier = Modifier.padding(start = 6.dp)) {
                                    Text(
                                        text = profile.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = profile.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                VaultSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = apex.warningAmber.copy(alpha = 0.55f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = apex.warningAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "No Recovery Backdoor",
                            style = MaterialTheme.typography.titleSmall,
                            color = apex.warningAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Apex Vault cannot reset or recover a forgotten master passphrase. Biometrics are a convenience unlock only—create and verify encrypted .apexvault backups regularly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { recoveryAcknowledged = !recoveryAcknowledged }
                            .testTag("recovery_ack_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = recoveryAcknowledged,
                            onCheckedChange = { recoveryAcknowledged = it },
                            modifier = Modifier.testTag("recovery_ack_checkbox")
                        )
                        Text(
                            text = "I understand I must remember my master passphrase and maintain encrypted backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = { onCreateVault(masterPassword, selectedProfile, passwordHint) },
                    enabled = canSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("create_vault_submit_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Deriving Argon2id Key…")
                    } else {
                        Text("Initialize Encrypted Vault", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun SecurityPillarCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
