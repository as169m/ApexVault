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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.crypto.PassphraseGenerationConfig
import com.example.core.crypto.PasswordGenerationConfig
import com.example.core.crypto.PasswordGeneratorEngine
import com.example.core.crypto.PasswordStrengthAnalyzer
import com.example.core.crypto.TokenFormat
import com.example.ui.components.StrengthMeterBar
import com.example.ui.components.VaultSurfaceCard
import com.example.ui.theme.LocalApexColors
import com.example.ui.theme.MonoCodeStyle
import kotlin.math.roundToInt

@Composable
fun GeneratorScreen(
    generator: PasswordGeneratorEngine,
    onCopyGenerated: (label: String, value: String) -> Unit,
    onSaveToVault: (secret: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Password state
    var pwLength by remember { mutableIntStateOf(20) }
    var pwUpper by remember { mutableStateOf(true) }
    var pwLower by remember { mutableStateOf(true) }
    var pwDigits by remember { mutableStateOf(true) }
    var pwSymbols by remember { mutableStateOf(true) }
    var pwNoAmbiguous by remember { mutableStateOf(false) }

    // Passphrase state
    var wordCount by remember { mutableIntStateOf(5) }
    var separator by remember { mutableStateOf("-") }
    var capitalize by remember { mutableStateOf(true) }
    var addDigit by remember { mutableStateOf(true) }
    var addSymbol by remember { mutableStateOf(false) }

    // Token state
    var tokenFormat by remember { mutableStateOf(TokenFormat.API_SECRET) }

    var generatedValue by remember { mutableStateOf("") }
    var regenTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        selectedTab, pwLength, pwUpper, pwLower, pwDigits, pwSymbols, pwNoAmbiguous,
        wordCount, separator, capitalize, addDigit, addSymbol, tokenFormat, regenTrigger
    ) {
        generatedValue = when (selectedTab) {
            0 -> generator.generatePassword(
                PasswordGenerationConfig(
                    length = pwLength,
                    includeUppercase = pwUpper,
                    includeLowercase = pwLower,
                    includeDigits = pwDigits,
                    includeSymbols = pwSymbols,
                    excludeAmbiguous = pwNoAmbiguous
                )
            )
            1 -> generator.generatePassphrase(
                PassphraseGenerationConfig(
                    wordCount = wordCount,
                    separator = separator,
                    capitalizeWords = capitalize,
                    appendDigit = addDigit,
                    appendSymbol = addSymbol
                )
            )
            else -> generator.generateToken(tokenFormat)
        }
    }

    val strength = remember(generatedValue) { PasswordStrengthAnalyzer.analyze(generatedValue) }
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
                    text = "Cryptographic Generator",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Unbiased SecureRandom CSPRNG · No history stored by default",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Password") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Passphrase") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Dev Tokens") })
            }
        }

        // Live Output Card
        item {
            VaultSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            ) {
                Text(
                    text = generatedValue,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(apex.codeBackground)
                        .padding(14.dp)
                        .testTag("generated_secret_text")
                )
                Spacer(modifier = Modifier.height(10.dp))
                StrengthMeterBar(result = strength)
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { regenTrigger++ },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("regenerate_secret_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Regenerate")
                    }
                    OutlinedButton(
                        onClick = { onCopyGenerated("Generated Secret", generatedValue) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_generated_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onSaveToVault(generatedValue) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_generated_to_vault_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.AddCircleOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Directly to New Vault Entry")
                }
            }
        }

        // Configuration controls
        item {
            VaultSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                when (selectedTab) {
                    0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Length", style = MaterialTheme.typography.titleSmall)
                            Text("$pwLength chars", style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = pwLength.toFloat(),
                            onValueChange = { pwLength = it.roundToInt() },
                            valueRange = 8f..64f
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(12, 16, 20, 24, 32, 64)) { preset ->
                                FilterChip(
                                    selected = pwLength == preset,
                                    onClick = { pwLength = preset },
                                    label = { Text("$preset") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        GeneratorToggleRow("Uppercase (A–Z)", pwUpper) { pwUpper = it }
                        GeneratorToggleRow("Lowercase (a–z)", pwLower) { pwLower = it }
                        GeneratorToggleRow("Digits (0–9)", pwDigits) { pwDigits = it }
                        GeneratorToggleRow("Symbols (!@#\$…)", pwSymbols) { pwSymbols = it }
                        GeneratorToggleRow("Exclude Ambiguous (I, l, 1, O, 0)", pwNoAmbiguous) { pwNoAmbiguous = it }
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Word Count", style = MaterialTheme.typography.titleSmall)
                            Text("$wordCount words", style = MonoCodeStyle, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = wordCount.toFloat(),
                            onValueChange = { wordCount = it.roundToInt() },
                            valueRange = 3f..10f,
                            steps = 6
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Separator", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("-", ".", "_", " ").forEach { sep ->
                                FilterChip(
                                    selected = separator == sep,
                                    onClick = { separator = sep },
                                    label = { Text(if (sep == " ") "Space" else sep) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        GeneratorToggleRow("Capitalize Words", capitalize) { capitalize = it }
                        GeneratorToggleRow("Include Random Digit", addDigit) { addDigit = it }
                        GeneratorToggleRow("Include Symbol", addSymbol) { addSymbol = it }
                    }
                    else -> {
                        Text("Developer & Security Token Formats", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TokenFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = tokenFormat == fmt,
                                    onClick = { tokenFormat = fmt },
                                    label = { Text(fmt.displayName) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tokenFormat.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = apex.warningAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
