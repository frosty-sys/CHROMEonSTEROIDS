package com.frostysys

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.frostysys.ui.tv.RnaTriggersExecutor
import com.frostysys.ui.tv.TvProfilePersistenceStore
import com.frostysys.ui.tv.TvResourceOptimizer
import com.frostysys.ui.tv.TvScreenTimeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RnaBootAndUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val allowedActions = setOf(
            Intent.ACTION_SHUTDOWN,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
        if (action !in allowedActions) return

        val appCtx = context.applicationContext
        if (action == Intent.ACTION_SHUTDOWN) {
            TvScreenTimeEngine.onScreenOffOrShutdown(appCtx)
            return
        }

        val isBootEvent = action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        // Defense-in-depth sanity check: reject suspiciously late synthetic boot broadcasts (>15 min uptime)
        if (isBootEvent && SystemClock.elapsedRealtime() > 15 * 60_000L) {
            return
        }

        TvProfilePersistenceStore.ensureProfilesSyncedOnBootOrUpdate(appCtx)
        TvScreenTimeEngine.recordForegroundPackage(appCtx, appCtx.packageName)

        if (isBootEvent) {
            RnaTriggersExecutor.handleDeviceBootOnce(
                context = appCtx,
                fromAccessibilityService = false
            )
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    TvResourceOptimizer.runStartupAppBlocker(appCtx)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}


