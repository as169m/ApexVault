package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apexPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "apex_vault_non_sensitive_prefs"
)

data class VaultPreferences(
    val themePreset: AppThemePreset = AppThemePreset.APEX_CYBER_BLUE,
    val autoLockTimeoutSeconds: Int = 300, // 5 minutes default
    val lockOnBackground: Boolean = true,
    val clipboardTimeoutSeconds: Int = 30,
    val screenPrivacyEnabled: Boolean = true,
    val hideOtpUntilTap: Boolean = false,
    val compactAuthenticatorLayout: Boolean = false
)

/**
 * Stores strictly non-sensitive UI & timeout preferences via Jetpack DataStore.
 * Never stores secrets, passwords, salts, or keys.
 */
class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val AUTO_LOCK_TIMEOUT_SECONDS = intPreferencesKey("auto_lock_timeout_seconds")
        val LOCK_ON_BACKGROUND = booleanPreferencesKey("lock_on_background")
        val CLIPBOARD_TIMEOUT_SECONDS = intPreferencesKey("clipboard_timeout_seconds")
        val SCREEN_PRIVACY_ENABLED = booleanPreferencesKey("screen_privacy_enabled")
        val HIDE_OTP_UNTIL_TAP = booleanPreferencesKey("hide_otp_until_tap")
        val COMPACT_AUTH_LAYOUT = booleanPreferencesKey("compact_auth_layout")
    }

    val preferencesFlow: Flow<VaultPreferences> = context.apexPrefsDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_PRESET]
        val theme = AppThemePreset.entries.firstOrNull { it.name == themeName }
            ?: AppThemePreset.APEX_CYBER_BLUE
        VaultPreferences(
            themePreset = theme,
            autoLockTimeoutSeconds = prefs[Keys.AUTO_LOCK_TIMEOUT_SECONDS] ?: 300,
            lockOnBackground = prefs[Keys.LOCK_ON_BACKGROUND] ?: true,
            clipboardTimeoutSeconds = prefs[Keys.CLIPBOARD_TIMEOUT_SECONDS] ?: 30,
            screenPrivacyEnabled = prefs[Keys.SCREEN_PRIVACY_ENABLED] ?: true,
            hideOtpUntilTap = prefs[Keys.HIDE_OTP_UNTIL_TAP] ?: false,
            compactAuthenticatorLayout = prefs[Keys.COMPACT_AUTH_LAYOUT] ?: false
        )
    }

    suspend fun setThemePreset(preset: AppThemePreset) {
        context.apexPrefsDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setAutoLockTimeoutSeconds(seconds: Int) {
        context.apexPrefsDataStore.edit { it[Keys.AUTO_LOCK_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setLockOnBackground(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.LOCK_ON_BACKGROUND] = enabled }
    }

    suspend fun setClipboardTimeoutSeconds(seconds: Int) {
        context.apexPrefsDataStore.edit { it[Keys.CLIPBOARD_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setScreenPrivacyEnabled(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.SCREEN_PRIVACY_ENABLED] = enabled }
    }

    suspend fun setHideOtpUntilTap(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.HIDE_OTP_UNTIL_TAP] = enabled }
    }

    suspend fun setCompactAuthenticatorLayout(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.COMPACT_AUTH_LAYOUT] = enabled }
    }
}
