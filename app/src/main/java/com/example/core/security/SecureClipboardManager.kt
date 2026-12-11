package com.example.core.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest

/**
 * Controlled clipboard handler:
 * - Marks copied values with ClipDescription.EXTRA_IS_SENSITIVE on Android 13+.
 * - Schedules timed clearing after the user-configured timeout.
 * - Verifies clipboard ownership via SHA-256 digest before clearing so unrelated content is preserved.
 */
class SecureClipboardManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clearJob: Job? = null
    private var lastOwnedDigest: ByteArray? = null

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun copySensitive(
        label: String,
        value: String,
        timeoutSeconds: Int = 30
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText(label, value).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        clipboard.setPrimaryClip(clip)
        lastOwnedDigest = sha256(value)

        clearJob?.cancel()
        if (timeoutSeconds > 0) {
            _statusBanner.value = "$label copied · auto-clears in ${timeoutSeconds}s"
            clearJob = scope.launch {
                delay(timeoutSeconds * 1000L)
                clearIfOwned()
            }
        } else {
            _statusBanner.value = "$label copied to sensitive clipboard"
        }
    }

    fun clearIfOwned() {
        clearJob?.cancel()
        clearJob = null
        val expectedDigest = lastOwnedDigest ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        try {
            val currentText = clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.text?.toString()
            if (currentText != null && sha256(currentText).contentEquals(expectedDigest)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    clipboard.clearPrimaryClip()
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        } catch (_: Exception) {
            // Android background clipboard restrictions may block background reads/clears
        } finally {
            lastOwnedDigest = null
            _statusBanner.value = null
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    private fun sha256(value: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    }
}
