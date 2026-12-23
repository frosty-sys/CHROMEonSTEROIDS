package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.ui.tv.RnaUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Slide-in translucent side drawers (#F8121521, 460dp) matching the full Compose launcher:
 * - Left: Devices & Web Companion Remote drawer
 * - Right: Updates & Plugin status drawer
 */
object UltraSideDrawers {

    fun showDevicesDrawer(
        activity: Activity,
        overlayHost: FrameLayout,
        onDismiss: () -> Unit
    ) {
        val ip = findLocalIpv4()
        val url = if (ip != null) "http://$ip:8765" else "Offline"

        showDrawerShell(activity, overlayHost, fromLeft = true, title = "Devices & Remote", onDismiss = onDismiss) { body ->
            body.addView(infoBlock(activity, "Web Companion", url, "#80DEEA"))
            body.addView(infoBlock(activity, "Status", if (ip != null) "Ready on LAN" else "Connect Wi-Fi / Ethernet", "#A6F2D1"))
            val note = TextView(activity).apply {
                text = "Open the URL above on your phone to control RNA. TV, send text, or browse files."
                setTextColor(Color.parseColor("#C6C5D4"))
                textSize = 13f
                setPadding(activity.dpPx(4), activity.dpPx(10), activity.dpPx(4), activity.dpPx(10))
            }
            body.addView(note)
        }
    }

    fun showUpdatesDrawer(
        activity: Activity,
        overlayHost: FrameLayout,
        scope: CoroutineScope,
        onDismiss: () -> Unit
    ) {
        showDrawerShell(activity, overlayHost, fromLeft = false, title = "Updates", onDismiss = onDismiss) { body ->
            val tvStatus = infoBlock(activity, "RNA. TV", "v${BuildConfig.VERSION_NAME}", "#BAC3FF")
            val pluginStatus = infoBlock(activity, "RNA Plugin", "Checking...", "#FFD584")
            val resultView = TextView(activity).apply {
                text = if (BuildConfig.IS_FDROID) "F-Droid builds update via F-Droid." else "Checking latest release..."
                setTextColor(Color.parseColor("#C6C5D4"))
                textSize = 13f
                setPadding(activity.dpPx(4), activity.dpPx(10), activity.dpPx(4), activity.dpPx(12))
            }
            body.addView(tvStatus)
            body.addView(pluginStatus)
            body.addView(resultView)

            if (!BuildConfig.IS_FDROID) {
                scope.launch {
                    val tvUpdate = runCatching { RnaUpdateManager.fetchLatestUpdateInfo(activity) }.getOrNull()
                    if (tvUpdate != null && tvUpdate.isNewerThanInstalled) {
                        resultView.text = "New RNA. TV v${tvUpdate.remoteVersionNormalized} available."
                        val dlBtn = makeDrawerBtn(activity, "Download RNA. TV v${tvUpdate.remoteVersionNormalized}") {
                            val url = tvUpdate.apkDownloadUrl.ifBlank { tvUpdate.releasePageUrl }
                                .ifBlank { RnaUpdateManager.GITHUB_RELEASES_PAGE_URL }
                            com.frostysys.ui.tv.openSafeExternalUrl(activity, url)
                        }
                        body.addView(dlBtn)
                    } else if (tvUpdate != null) {
                        resultView.text = "RNA. TV is up to date."
                    } else {
                        resultView.text = "Could not reach GitHub Releases."
                    }

                    val plugUpdate = runCatching { RnaUpdateManager.checkPluginUpdateIfInstalled(activity) }.getOrNull()
                    val plugVal = pluginStatus.getChildAt(1) as? TextView
                    if (plugUpdate != null) {
                        plugVal?.text = "v${plugUpdate.installedVersion} → v${plugUpdate.remoteVersion}"
                        val btn = makeDrawerBtn(activity, "Update Plugin v${plugUpdate.remoteVersion}") {
                            scope.launch {
                                RnaUpdateManager.downloadAndInstallPluginApk(
                                    context = activity,
                                    preferredUrl = plugUpdate.apkDownloadUrl,
                                    preferredAssetName = plugUpdate.apkAssetName,
                                    expectedSha256Hint = plugUpdate.expectedSha256,
                                    checksumsUrlHint = plugUpdate.checksumsUrl,
                                    onStatus = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show() }
                                )
                            }
                        }
                        body.addView(btn)
                    } else {
                        plugVal?.text = "Up to date"
                    }
                }
            }
        }
    }

    private fun showDrawerShell(
        activity: Activity,
        overlayHost: FrameLayout,
        fromLeft: Boolean,
        title: String,
        onDismiss: () -> Unit,
        populate: (LinearLayout) -> Unit
    ) {
        overlayHost.removeAllViews()
        overlayHost.visibility = View.VISIBLE

        val scrim = View(activity).apply {
            setBackgroundColor(Color.parseColor("#88000000"))
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8121521"))
            setPadding(activity.dpPx(28), activity.dpPx(28), activity.dpPx(28), activity.dpPx(24))
            isClickable = true
        }
        val closeAction = {
            UltraMotionEngine.animateDrawerOut(panel, toLeft = fromLeft) {
                overlayHost.removeAllViews()
                overlayHost.visibility = View.GONE
                onDismiss()
            }
        }
        scrim.setOnClickListener { closeAction() }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, activity.dpPx(18))
        }
        header.addView(TextView(activity).apply {
            text = title
            setTextColor(Color.parseColor("#E3E1EC"))
            textSize = 22f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val closeBtn = TextView(activity).apply {
            text = "Close"
            setTextColor(Color.parseColor("#E3E1EC"))
            textSize = 12.5f
            isFocusable = true
            isClickable = true
            setBackgroundResource(R.drawable.ultra_pill_selector)
            setPadding(activity.dpPx(16), activity.dpPx(8), activity.dpPx(16), activity.dpPx(8))
            setOnFocusChangeListener { v, f ->
                (v as TextView).setTextColor(if (f) Color.parseColor("#12131A") else Color.parseColor("#E3E1EC"))
            }
            setOnClickListener { closeAction() }
        }
        header.addView(closeBtn)
        panel.addView(header)

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        populate(body)
        scroll.addView(body)
        panel.addView(scroll)

        overlayHost.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlayHost.addView(
            panel,
            FrameLayout.LayoutParams(
                activity.dpPx(460),
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (fromLeft) Gravity.START else Gravity.END
            )
        )
        UltraFontApplier.applyRecursively(panel)
        UltraMotionEngine.animateDrawerIn(panel, fromLeft = fromLeft)
        closeBtn.post { closeBtn.requestFocus() }
    }

    private fun infoBlock(activity: Activity, k: String, v: String, accentHex: String): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.ultra_card_selector)
            setPadding(activity.dpPx(16), activity.dpPx(14), activity.dpPx(16), activity.dpPx(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = activity.dpPx(10) }
            addView(TextView(activity).apply {
                text = k
                setTextColor(Color.parseColor("#C6C5D4"))
                textSize = 13.5f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(activity).apply {
                text = v
                setTextColor(Color.parseColor(accentHex))
                textSize = 13f
                tag = "font_mono"
            })
        }

    private fun makeDrawerBtn(activity: Activity, label: String, onClick: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            setTextColor(Color.parseColor("#E3E1EC"))
            textSize = 13.5f
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.ultra_pill_selector)
            setPadding(activity.dpPx(18), activity.dpPx(12), activity.dpPx(18), activity.dpPx(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = activity.dpPx(8) }
            setOnFocusChangeListener { v, f ->
                (v as TextView).setTextColor(if (f) Color.parseColor("#12131A") else Color.parseColor("#E3E1EC"))
            }
            setOnClickListener { onClick() }
        }

    private fun findLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    }.getOrNull()
}
