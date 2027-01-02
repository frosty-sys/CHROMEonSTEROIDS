package com.frostysys.chrome.util

import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * Shared dialogs for JS alert/confirm/prompt and HTTP Basic/Digest authentication across
 * both WebView and GeckoView engines.
 */
object WebViewDialogHelper {

    fun showAlert(context: Context, title: String, message: String, onDone: () -> Unit) {
        AlertDialog.Builder(context)
            .setTitle(title.ifBlank { "Page alert" })
            .setMessage(message)
            .setPositiveButton("OK") { _, _ -> onDone() }
            .setOnCancelListener { onDone() }
            .show()
    }

    fun showConfirm(context: Context, title: String, message: String, onResult: (Boolean) -> Unit) {
        var answered = false
        fun reply(ok: Boolean) {
            if (!answered) {
                answered = true
                onResult(ok)
            }
        }
        AlertDialog.Builder(context)
            .setTitle(title.ifBlank { "Confirm" })
            .setMessage(message)
            .setPositiveButton("OK") { _, _ -> reply(true) }
            .setNegativeButton("Cancel") { _, _ -> reply(false) }
            .setOnCancelListener { reply(false) }
            .show()
    }

    fun showPrompt(
        context: Context,
        title: String,
        message: String,
        defaultValue: String,
        onResult: (String?) -> Unit
    ) {
        var answered = false
        fun reply(value: String?) {
            if (!answered) {
                answered = true
                onResult(value)
            }
        }
        val input = EditText(context).apply {
            setText(defaultValue)
            setSelection(defaultValue.length)
        }
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * context.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            if (message.isNotBlank()) {
                addView(TextView(context).apply { text = message })
            }
            addView(input)
        }
        AlertDialog.Builder(context)
            .setTitle(title.ifBlank { "Input required" })
            .setView(wrap)
            .setPositiveButton("OK") { _, _ -> reply(input.text?.toString().orEmpty()) }
            .setNegativeButton("Cancel") { _, _ -> reply(null) }
            .setOnCancelListener { reply(null) }
            .show()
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
        val userInput = EditText(context).apply { hint = "Username" }
        val passInput = EditText(context).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * context.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            val detail = if (realm.isNotBlank()) "$host ($realm) requires sign in." else "$host requires sign in."
            addView(TextView(context).apply { text = detail })
            addView(userInput)
            addView(passInput)
        }
        AlertDialog.Builder(context)
            .setTitle("Authentication required")
            .setView(wrap)
            .setPositiveButton("Sign in") { _, _ ->
                reply(userInput.text?.toString().orEmpty(), passInput.text?.toString().orEmpty())
            }
            .setNegativeButton("Cancel") { _, _ -> reply(null, null) }
            .setOnCancelListener { reply(null, null) }
            .show()
    }
}
