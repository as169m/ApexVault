package com.example.providers.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.example.ApexVaultContainer
import com.example.MainActivity
import com.example.R
import com.example.core.model.VaultEntry
import com.example.core.security.VaultSessionState
import java.net.IDN
import java.net.URI

/**
 * Strict domain and application package matcher protecting against lookalike/punycode
 * domains and unsafe wildcard matches.
 */
object AutofillDomainMatcher {
    fun normalizeHost(rawUrlOrDomain: String): String? {
        val trimmed = rawUrlOrDomain.trim().lowercase()
        if (trimmed.isEmpty()) return null
        val host = try {
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            URI(withScheme).host?.lowercase()
        } catch (_: Exception) {
            null
        } ?: return null

        return try {
            IDN.toASCII(host).trimEnd('.')
        } catch (_: Exception) {
            null
        }
    }

    fun matches(entry: VaultEntry, targetPackage: String?, targetWebDomain: String?): Boolean {
        if (entry.isTrashed) return false

        // 1. Exact Android package association check
        if (!targetPackage.isNullOrBlank() &&
            entry.packageName.isNotBlank() &&
            entry.packageName.equals(targetPackage.trim(), ignoreCase = true)
        ) {
            return true
        }

        // 2. Strict ASCII-normalized host check (exact host or direct subdomain, no unsafe wildcards)
        if (!targetWebDomain.isNullOrBlank() && entry.url.isNotBlank()) {
            val requestedHost = normalizeHost(targetWebDomain) ?: return false
            val entryHost = normalizeHost(entry.url) ?: return false
            if (requestedHost == entryHost) return true
            if (requestedHost.endsWith(".$entryHost") && entryHost.contains('.')) return true
        }

        return false
    }
}

/**
 * Genuine Android AutofillService implementation (never uses Accessibility Services).
 * Requires unlocked vault session before offering credential datasets, and verifies
 * package / host identity before suggesting accounts.
 */
@RequiresApi(Build.VERSION_CODES.O)
class ApexAutofillService : AutofillService() {

    private data class ParsedForm(
        var usernameId: AutofillId? = null,
        var passwordId: AutofillId? = null,
        var webDomain: String? = null,
        var packageName: String? = null
    )

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled) return
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }

        val form = parseAssistStructure(structure)
        val usernameId = form.usernameId
        val passwordId = form.passwordId
        if (usernameId == null && passwordId == null) {
            callback.onSuccess(null)
            return
        }

        val container = ApexVaultContainer.get(applicationContext)
        val sessionState = container.sessionManager.sessionState.value

        if (sessionState !is VaultSessionState.Unlocked) {
            // Authentication-gated response when vault is locked
            val authIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                1001,
                authIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                setTextViewText(android.R.id.text1, getString(R.string.autofill_unlock_prompt))
            }
            val ids = listOfNotNull(usernameId, passwordId).toTypedArray()
            val response = FillResponse.Builder()
                .setAuthentication(ids, pendingIntent.intentSender, presentation)
                .build()
            callback.onSuccess(response)
            return
        }

        val matches = container.repository.entries.value.filter { entry ->
            AutofillDomainMatcher.matches(entry, form.packageName, form.webDomain)
        }

        if (matches.isEmpty()) {
            callback.onSuccess(null)
            return
        }

        val responseBuilder = FillResponse.Builder()
        var addedDatasets = 0

        for (entry in matches.take(8)) {
            val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                val subtitle = entry.username.ifBlank { entry.email }.ifBlank { entry.title }
                setTextViewText(android.R.id.text1, "${entry.title} · $subtitle")
            }
            @Suppress("DEPRECATION")
            val datasetBuilder = Dataset.Builder(presentation)
            var hasField = false
            val userValue = entry.username.ifBlank { entry.email }
            if (usernameId != null && userValue.isNotBlank()) {
                @Suppress("DEPRECATION")
                datasetBuilder.setValue(usernameId, AutofillValue.forText(userValue))
                hasField = true
            }
            if (passwordId != null && entry.secret.isNotBlank()) {
                @Suppress("DEPRECATION")
                datasetBuilder.setValue(passwordId, AutofillValue.forText(entry.secret))
                hasField = true
            }
            if (hasField) {
                responseBuilder.addDataset(datasetBuilder.build())
                addedDatasets++
            }
        }

        val saveIds = listOfNotNull(usernameId, passwordId).toTypedArray()
        if (saveIds.isNotEmpty()) {
            val saveType = when {
                usernameId != null && passwordId != null ->
                    SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD
                passwordId != null -> SaveInfo.SAVE_DATA_TYPE_PASSWORD
                else -> SaveInfo.SAVE_DATA_TYPE_USERNAME
            }
            responseBuilder.setSaveInfo(SaveInfo.Builder(saveType, saveIds).build())
        }

        callback.onSuccess(if (addedDatasets > 0) responseBuilder.build() else null)
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // Explicit user confirmation inside Apex Vault is preferred for saving new credentials
        callback.onSuccess()
    }

    private fun parseAssistStructure(structure: AssistStructure): ParsedForm {
        val form = ParsedForm(
            packageName = structure.activityComponent?.packageName
        )
        for (i in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(i).rootViewNode
            traverseNode(root, form)
        }
        return form
    }

    private fun traverseNode(node: AssistStructure.ViewNode, form: ParsedForm) {
        if (!node.webDomain.isNullOrBlank() && form.webDomain == null) {
            form.webDomain = node.webDomain
        }
        val autofillId = node.autofillId
        val hints = node.autofillHints?.map { it.lowercase() }.orEmpty()
        val idEntry = node.idEntry?.lowercase().orEmpty()
        val hintText = node.hint?.lowercase().orEmpty()

        if (autofillId != null) {
            val isPassword = hints.any { it.contains(View.AUTOFILL_HINT_PASSWORD) } ||
                idEntry.contains("password") || idEntry.contains("passwd") ||
                hintText.contains("password")
            val isUsername = hints.any {
                it.contains(View.AUTOFILL_HINT_USERNAME) || it.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS)
            } || idEntry.contains("user") || idEntry.contains("email") || idEntry.contains("login") ||
                hintText.contains("username") || hintText.contains("email")

            if (isPassword && form.passwordId == null) {
                form.passwordId = autofillId
            } else if (isUsername && form.usernameId == null) {
                form.usernameId = autofillId
            }
        }

        for (i in 0 until node.childCount) {
            traverseNode(node.getChildAt(i), form)
        }
    }
}
