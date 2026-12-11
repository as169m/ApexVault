package com.example.core.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.view.autofill.AutofillManager
import androidx.biometric.BiometricManager
import com.example.core.crypto.KeystoreCapabilities
import com.example.core.crypto.KeystoreManager
import java.io.File

data class DeviceSecurityReport(
    val keystore: KeystoreCapabilities,
    val strongBiometricAvailable: Boolean,
    val biometricStatusText: String,
    val autofillSupported: Boolean,
    val autofillEnabledForApex: Boolean,
    val isDebuggableBuild: Boolean,
    val rootIndicatorsFound: Boolean,
    val androidVersionLabel: String
)

/**
 * Provides transparent, factual security diagnostics without fabricating synthetic scores.
 * Root detection is strictly advisory and never treated as a security boundary.
 */
class DeviceSecurityDiagnostics(
    private val context: Context,
    private val keystoreManager: KeystoreManager
) {
    fun inspect(): DeviceSecurityReport {
        val keystoreCaps = keystoreManager.inspectCapabilities()

        val biometricManager = BiometricManager.from(context)
        val authResult = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        val strongBiometric = authResult == BiometricManager.BIOMETRIC_SUCCESS
        val bioText = when (authResult) {
            BiometricManager.BIOMETRIC_SUCCESS -> "Class 3 Strong Biometrics ready"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Hardware present · No biometrics enrolled"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "No strong biometric sensor detected"
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Biometric sensor temporarily unavailable"
            else -> "Biometric authentication unavailable"
        }

        val autofillSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        val autofillEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = context.getSystemService(AutofillManager::class.java)
                manager?.hasEnabledAutofillServices() == true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val rootAdvisory = checkRootAdvisoryIndicators()

        return DeviceSecurityReport(
            keystore = keystoreCaps,
            strongBiometricAvailable = strongBiometric,
            biometricStatusText = bioText,
            autofillSupported = autofillSupported,
            autofillEnabledForApex = autofillEnabled,
            isDebuggableBuild = debuggable,
            rootIndicatorsFound = rootAdvisory,
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    private fun checkRootAdvisoryIndicators(): Boolean {
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/app/Superuser.apk"
        )
        val buildTags = Build.TAGS
        val hasTestKeys = buildTags != null && buildTags.contains("test-keys")
        return hasTestKeys || suPaths.any { path ->
            try {
                File(path).exists()
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
