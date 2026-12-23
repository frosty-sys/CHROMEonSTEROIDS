package com.frostysys

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.frostysys.ui.theme.MyApplicationTheme
import com.frostysys.ui.tv.RemappedKeyActionType
import com.frostysys.ui.tv.RnaAdbEngine
import com.frostysys.ui.tv.RnaAdbTvAppScreen
import com.frostysys.ui.tv.TvPerformanceMode
import com.frostysys.ui.tv.loadRemappedKeyBindings

/**
 * Standalone full-screen Activity for "ADB Tools" on Android TV.
 * Running as its own Activity isolates the window and D-Pad focus hierarchy completely so the
 * launcher behind it can never steal focus when opening or auto-connecting.
 */
class RnaAdbToolsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.decorView?.filterTouchesWhenObscured = true
        enableEdgeToEdge()
        TvPerformanceMode.syncFromPrefs(this)
        RnaAdbEngine.syncPreferences(this)

        setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    RnaAdbTvAppScreen(
                        onClose = { finish() }
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val prefs = getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val bindings = loadRemappedKeyBindings(prefs)
        val matched = bindings.firstOrNull { it.enabled && it.keyCode == event.keyCode }
        if (matched != null && matched.actionType == RemappedKeyActionType.RNA_HOME) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val homeIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_OPEN_TV_LAUNCHER, true)
                    putExtra(MainActivity.EXTRA_RESET_TO_HOME_TAB, true)
                }
                startActivity(homeIntent)
                finish()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
