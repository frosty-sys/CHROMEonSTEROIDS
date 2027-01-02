package com.frostysys.chrome.util

import android.content.Context
import android.text.InputType
import android.widget.LinearLayout
import com.frostysys.R
import com.frostysys.chrome.ui.SteroidsExpressiveDialog

/**
 * Shared dialogs for JS alert/confirm/prompt and HTTP Basic/Digest authentication across
 * both WebView and GeckoView engines.
 */
object WebViewDialogHelper {

    fun showAlert(context: Context, title: String, message: String, onDone: () -> Unit) {
        var answered = false
        fun done() {
            if (!answered) {
                answered = true
                onDone()
            }
        }
        SteroidsExpressiveDialog.show(
            context = context,
            title = title.ifBlank { "Page alert" },
            message = message,
            badge = "SITE PROMPT",
            iconRes = R.drawable.ic_info,
            primaryLabel = "OK",
            onPrimary = { done() },
            onCancelOrDismiss = { done() }
        )
    }

    fun showConfirm(context: Context, title: String, message: String, onResult: (Boolean) -> Unit) {
        SteroidsExpressiveDialog.showConfirm(
            context = context,
            title = title.ifBlank { "Confirm" },
            message = message,
            badge = "SITE PROMPT",
            iconRes = R.drawable.ic_info,
            positiveLabel = "OK",
            negativeLabel = "Cancel",
            onResult = onResult
        )
    }

    fun showPrompt(
        context: Context,
        title: String,
        message: String,
        defaultValue: String,
        onResult: (String?) -> Unit
    ) {
        SteroidsExpressiveDialog.showInput(
            context = context,
            title = title.ifBlank { "Input required" },
            message = message.takeIf { it.isNotBlank() },
            badge = "SITE PROMPT",
            iconRes = R.drawable.ic_edit,
            hint = "Enter value",
            initialValue = defaultValue,
            positiveLabel = "OK",
            negativeLabel = "Cancel",
            onResult = onResult
        )
    }

    fun showHttpAuth(
        context: Context,
        host: String,
        realm: String,
        onResult: (username: String?, password: String?) -> Unit
    ) {
        var answered = false
        fun reply(u: String?, p: String?) {
            if (!answered) {
                answered = true
                onResult(u, p)
            }
        }
        val userInput = SteroidsExpressiveDialog.makePillInput(context, "Username")
        val passInput = SteroidsExpressiveDialog.makePillInput(
            context,
            "Password",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(userInput)
            addView(passInput)
        }
        val detail = if (realm.isNotBlank()) "$host ($realm) requires sign in." else "$host requires sign in."
        SteroidsExpressiveDialog.show(
            context = context,
            title = "Authentication required",
            message = detail,
            badge = "AUTH",
            iconRes = R.drawable.ic_lock,
            metaPrimary = host,
            metaSecondary = realm.takeIf { it.isNotBlank() },
            customView = wrap,
            primaryLabel = "Sign in",
            onPrimary = {
                reply(userInput.text?.toString().orEmpty(), passInput.text?.toString().orEmpty())
            },
            secondaryLabel = "Cancel",
            onSecondary = { reply(null, null) },
            onCancelOrDismiss = { reply(null, null) }
        )
    }
}
