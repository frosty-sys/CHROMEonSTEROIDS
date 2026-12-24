package com.frostysys.ui.tv.ultralite

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.ui.tv.RnaBackgroundUpdateManager
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import com.frostysys.ui.tv.RnaQrCodeGenerator
import com.frostysys.ui.tv.RnaUpdateManager
import com.frostysys.ui.tv.openSafeExternalUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Slide-in translucent side drawers (460dp) matching the full Compose launcher:
 * - Left: Devices & Web Companion Remote drawer (QR code, pairing PIN, pending approval,
 *         connected controllers with disconnect, Wi-Fi/Bluetooth shortcuts)
 * - Right: Updates & RNA Plugin status drawer (distinguishes Not Installed vs Up to date vs Update Available)
 */
object UltraSideDrawers {

    fun showDevicesDrawer(
        activity: Activity,
        overlayHost: FrameLayout,
        scope: CoroutineScope,
        onDismiss: () -> Unit
    ) {
        val jobs = mutableListOf<Job>()
        val cleanup: () -> Unit = {
            jobs.forEach { it.cancel() }
            jobs.clear()
        }

        showDrawerShell(
            activity = activity,
            overlayHost = overlayHost,
            fromLeft = true,
            title = "Devices & Remote",
            onCloseExtra = cleanup,
            onDismiss = onDismiss
        ) { body ->
            val ip = findLocalIpv4()
            val port = RnaControllerNetworkBridge.WEB_COMPANION_PORT

            // QR Code + Web Companion Card
            val qrCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.ultra_card_selector)
                setPadding(activity.dpPx(14), activity.dpPx(14), activity.dpPx(14), activity.dpPx(14))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = activity.dpPx(12) }
            }
            val qrImg = ImageView(activity).apply {
                contentDescription = "Web Companion QR code"
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(activity.ultraColor(R.color.ultra_white))
                setPadding(activity.dpPx(6), activity.dpPx(6), activity.dpPx(6), activity.dpPx(6))
                layoutParams = LinearLayout.LayoutParams(activity.dpPx(104), activity.dpPx(104)).apply {
                    marginEnd = activity.dpPx(14)
                }
            }
            val qrMeta = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val qrUrlText = TextView(activity).apply {
                text = if (ip != null) "http://$ip:$port" else "Offline"
                setTextColor(activity.ultraColor(R.color.ultra_cyan))
                textSize = 12.5f
                tag = "font_mono"
            }
            val pinLabel = TextView(activity).apply {
                text = "PAIRING PIN"
                setTextColor(activity.ultraColor(R.color.ultra_outline))
                textSize = 10.5f
                setPadding(0, activity.dpPx(8), 0, activity.dpPx(2))
            }
            val pinValue = TextView(activity).apply {
                text = RnaControllerNetworkBridge.pinCodeSlot1.value
                setTextColor(activity.ultraColor(R.color.ultra_primary))
                textSize = 20f
                tag = "font_mono"
            }
            qrMeta.addView(TextView(activity).apply {
                text = "WEB COMPANION"
                setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                textSize = 12f
                tag = "font_display"
                typeface = UltraFontApplier.displayTypeface(activity, bold = true)
            })
            qrMeta.addView(qrUrlText)
            qrMeta.addView(pinLabel)
            qrMeta.addView(pinValue)
            qrCard.addView(qrImg)
            qrCard.addView(qrMeta)
            body.addView(qrCard)

            body.addView(infoBlock(activity, "Status", if (ip != null) "Ready on LAN" else "Offline", R.color.ultra_emerald))

            // Pending Pairing Approval Container (live)
            val pendingHolder = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            body.addView(pendingHolder)

            // Connected Controllers Container (live)
            body.addView(TextView(activity).apply {
                text = "Connected Controllers"
                setTextColor(activity.ultraColor(R.color.ultra_on_surface_variant))
                textSize = 12.5f
                tag = "font_display"
                typeface = UltraFontApplier.displayTypeface(activity, bold = true)
                setPadding(activity.dpPx(4), activity.dpPx(8), 0, activity.dpPx(6))
            })
            val controllersHolder = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            body.addView(controllersHolder)

            // Quick Connectivity Shortcuts
            val shortcutsRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = activity.dpPx(12) }
            }
            val wifiBtn = makeDrawerBtn(activity, "Wi-Fi Settings") {
                runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = activity.dpPx(6)
                }
            }
            val btBtn = makeDrawerBtn(activity, "Bluetooth") {
                runCatching { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = activity.dpPx(6)
                }
            }
            shortcutsRow.addView(wifiBtn)
            shortcutsRow.addView(btBtn)
            body.addView(shortcutsRow)

            // Observe Pairing PIN & render QR Bitmap
            jobs += scope.launch {
                RnaControllerNetworkBridge.pinCodeSlot1.collectLatest { pin ->
                    pinValue.text = pin
                    val activeIp = findLocalIpv4()
                    val fullUrl = if (activeIp != null) "http://$activeIp:$port/?pin=$pin" else null
                    qrUrlText.text = if (activeIp != null) "http://$activeIp:$port" else "Offline"
                    if (fullUrl != null) {
                        val bmp = withContext(Dispatchers.Default) {
                            renderQrBitmap(activity, fullUrl, sizePx = 280)
                        }
                        if (bmp != null) {
                            qrImg.setImageBitmap(bmp)
                            qrImg.visibility = View.VISIBLE
                        }
                    } else {
                        qrImg.setImageDrawable(null)
                        qrImg.visibility = View.GONE
                    }
                }
            }

            // Observe Pending Pairing Approval
            jobs += scope.launch {
                RnaControllerNetworkBridge.pendingPairingApproval.collectLatest { req ->
                    pendingHolder.removeAllViews()
                    if (req == null) {
                        pendingHolder.visibility = View.GONE
                    } else {
                        pendingHolder.visibility = View.VISIBLE
                        val card = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setBackgroundResource(R.drawable.ultra_card_selector)
                            setPadding(activity.dpPx(14), activity.dpPx(12), activity.dpPx(14), activity.dpPx(12))
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = activity.dpPx(10) }
                        }
                        card.addView(TextView(activity).apply {
                            text = "Pairing Request"
                            setTextColor(activity.ultraColor(R.color.ultra_amber))
                            textSize = 13f
                            tag = "font_display"
                            typeface = UltraFontApplier.displayTypeface(activity, bold = true)
                        })
                        card.addView(TextView(activity).apply {
                            text = "${req.deviceName} (${req.ipAddress}) • Slot ${req.targetSlot}"
                            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                            textSize = 12.5f
                            setPadding(0, activity.dpPx(4), 0, activity.dpPx(8))
                        })
                        val btnRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                        val approveBtn = makeDrawerBtn(activity, "Approve") {
                            RnaControllerNetworkBridge.resolvePendingPairing(req.id, approved = true)
                        }.apply {
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = activity.dpPx(6)
                            }
                        }
                        val rejectBtn = makeDrawerBtn(activity, "Reject") {
                            RnaControllerNetworkBridge.resolvePendingPairing(req.id, approved = false)
                        }.apply {
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginStart = activity.dpPx(6)
                            }
                        }
                        btnRow.addView(approveBtn)
                        btnRow.addView(rejectBtn)
                        card.addView(btnRow)
                        pendingHolder.addView(card)
                        UltraFontApplier.applyRecursively(card)
                    }
                }
            }

            // Observe Connected Controllers
            jobs += scope.launch {
                RnaControllerNetworkBridge.connectedControllers.collectLatest { list ->
                    controllersHolder.removeAllViews()
                    if (list.isEmpty()) {
                        controllersHolder.addView(infoBlock(activity, "Controllers", "None connected", R.color.ultra_outline))
                    } else {
                        list.forEach { ctrl ->
                            val card = LinearLayout(activity).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setBackgroundResource(R.drawable.ultra_card_selector)
                                setPadding(activity.dpPx(14), activity.dpPx(10), activity.dpPx(14), activity.dpPx(10))
                                layoutParams = LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = activity.dpPx(8) }
                            }
                            val textCol = LinearLayout(activity).apply {
                                orientation = LinearLayout.VERTICAL
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                            }
                            textCol.addView(TextView(activity).apply {
                                text = "P${ctrl.slot} • ${ctrl.deviceName}"
                                setTextColor(activity.ultraColor(R.color.ultra_on_surface))
                                textSize = 13f
                                tag = "font_display"
                                typeface = UltraFontApplier.displayTypeface(activity, bold = true)
                            })
                            textCol.addView(TextView(activity).apply {
                                text = "${ctrl.ipAddress} • ${ctrl.mode.label}"
                                setTextColor(activity.ultraColor(R.color.ultra_outline))
                                textSize = 11.5f
                                tag = "font_mono"
                            })
                            val discBtn = TextView(activity).apply {
                                text = "Disconnect"
                                setTextColor(activity.ultraColor(R.color.ultra_coral))
                                textSize = 11.5f
                                isFocusable = true
                                isClickable = true
                                setBackgroundResource(R.drawable.ultra_pill_selector)
                                setPadding(activity.dpPx(12), activity.dpPx(6), activity.dpPx(12), activity.dpPx(6))
                                setOnFocusChangeListener { v, f ->
                                    (v as TextView).setTextColor(
                                        if (f) activity.ultraColor(R.color.ultra_on_focus_white)
                                        else activity.ultraColor(R.color.ultra_coral)
                                    )
                                }
                                setOnClickListener {
                                    RnaControllerNetworkBridge.disconnectController(ctrl.deviceId)
                                }
                            }
                            card.addView(textCol)
                            card.addView(discBtn)
                            controllersHolder.addView(card)
                            UltraFontApplier.applyRecursively(card)
                        }
                    }
                }
            }
        }
    }

    fun showUpdatesDrawer(
        activity: Activity,
        overlayHost: FrameLayout,
        scope: CoroutineScope,
        onDismiss: () -> Unit
    ) {
        showDrawerShell(activity, overlayHost, fromLeft = false, title = "Updates", onDismiss = onDismiss) { body ->
            val tvStatus = infoBlock(activity, "RNA. TV", "v${BuildConfig.VERSION_NAME}", R.color.ultra_primary)
            val pluginStatus = infoBlock(activity, "RNA Plugin", "Checking...", R.color.ultra_amber)
            val resultView = TextView(activity).apply {
                text = if (BuildConfig.IS_FDROID) "F-Droid builds update via F-Droid." else "Checking latest release..."
                setTextColor(activity.ultraColor(R.color.ultra_on_surface_variant))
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
                            openSafeExternalUrl(activity, url)
                        }
                        body.addView(dlBtn)
                    } else if (tvUpdate != null) {
                        resultView.text = "RNA. TV is up to date."
                    } else {
                        resultView.text = "Could not reach GitHub Releases."
                    }

                    val installedPluginVer = RnaUpdateManager.getInstalledPluginVersion(activity)
                    val plugStatus = runCatching { RnaUpdateManager.fetchPluginStoreStatus(activity) }.getOrNull()
                    val plugVal = pluginStatus.getChildAt(1) as? TextView
                    when {
                        installedPluginVer == null -> {
                            plugVal?.text = "Not Installed"
                            plugVal?.setTextColor(activity.ultraColor(R.color.ultra_outline))
                            if (plugStatus != null && plugStatus.apkDownloadUrl.isNotBlank()) {
                                val btn = makeDrawerBtn(activity, "Install RNA Plugin v${plugStatus.remoteVersion}") {
                                    RnaBackgroundUpdateManager.startPluginUpdateDownload(
                                        context = activity,
                                        preferredUrl = plugStatus.apkDownloadUrl,
                                        preferredAssetName = plugStatus.apkAssetName,
                                        versionLabel = plugStatus.remoteVersion,
                                        expectedSha256Hint = plugStatus.expectedSha256,
                                        checksumsUrlHint = plugStatus.checksumsUrl
                                    )
                                    Toast.makeText(activity, "Downloading RNA Plugin in background...", Toast.LENGTH_SHORT).show()
                                }
                                body.addView(btn)
                            }
                        }
                        plugStatus?.updateAvailable == true -> {
                            plugVal?.text = "v$installedPluginVer → v${plugStatus.remoteVersion}"
                            plugVal?.setTextColor(activity.ultraColor(R.color.ultra_amber))
                            val btn = makeDrawerBtn(activity, "Update Plugin v${plugStatus.remoteVersion}") {
                                RnaBackgroundUpdateManager.startPluginUpdateDownload(
                                    context = activity,
                                    preferredUrl = plugStatus.apkDownloadUrl,
                                    preferredAssetName = plugStatus.apkAssetName,
                                    versionLabel = plugStatus.remoteVersion,
                                    expectedSha256Hint = plugStatus.expectedSha256,
                                    checksumsUrlHint = plugStatus.checksumsUrl
                                )
                                Toast.makeText(activity, "Downloading RNA Plugin in background...", Toast.LENGTH_SHORT).show()
                            }
                            body.addView(btn)
                        }
                        plugStatus != null && plugStatus.apkDownloadUrl.isNotBlank() -> {
                            plugVal?.text = "Up to date (v$installedPluginVer)"
                            plugVal?.setTextColor(activity.ultraColor(R.color.ultra_emerald))
                        }
                        else -> {
                            plugVal?.text = "Installed v$installedPluginVer"
                            plugVal?.setTextColor(activity.ultraColor(R.color.ultra_on_surface_variant))
                        }
                    }
                }
            }
        }
    }

    private fun renderQrBitmap(activity: Activity, payload: String, sizePx: Int): Bitmap? = runCatching {
        val qr = RnaQrCodeGenerator.encode(payload)
        val quiet = 2
        val totalModules = qr.size + quiet * 2
        val scale = (sizePx / totalModules).coerceAtLeast(1)
        val dim = totalModules * scale
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val white = activity.ultraColor(R.color.ultra_white)
        val dark = activity.ultraColor(R.color.ultra_qr_module)
        val pixels = IntArray(dim * dim) { white }
        for (my in 0 until qr.size) {
            for (mx in 0 until qr.size) {
                if (!qr.get(mx, my)) continue
                val px0 = (mx + quiet) * scale
                val py0 = (my + quiet) * scale
                for (dy in 0 until scale) {
                    val rowOff = (py0 + dy) * dim + px0
                    for (dx in 0 until scale) {
                        pixels[rowOff + dx] = dark
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, dim, 0, 0, dim, dim)
        bmp
    }.getOrNull()

    private fun showDrawerShell(
        activity: Activity,
        overlayHost: FrameLayout,
        fromLeft: Boolean,
        title: String,
        onCloseExtra: () -> Unit = {},
        onDismiss: () -> Unit,
        populate: (LinearLayout) -> Unit
    ) {
        overlayHost.removeAllViews()
        overlayHost.visibility = View.VISIBLE

        val scrim = View(activity).apply {
            setBackgroundColor(activity.ultraColor(R.color.ultra_scrim_drawer))
        }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(activity.ultraColor(R.color.ultra_drawer_surface))
            setPadding(activity.dpPx(28), activity.dpPx(28), activity.dpPx(28), activity.dpPx(24))
            isClickable = true
        }
        val closeAction = {
            onCloseExtra()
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
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 22f
            tag = "font_display"
            typeface = UltraFontApplier.displayTypeface(context, bold = true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val closeBtn = TextView(activity).apply {
            text = "Close"
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 12.5f
            isFocusable = true
            isClickable = true
            setBackgroundResource(R.drawable.ultra_pill_selector)
            setPadding(activity.dpPx(16), activity.dpPx(8), activity.dpPx(16), activity.dpPx(8))
            setOnFocusChangeListener { v, f ->
                (v as TextView).setTextColor(
                    if (f) activity.ultraColor(R.color.ultra_on_focus_white)
                    else activity.ultraColor(R.color.ultra_on_surface)
                )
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

    private fun infoBlock(activity: Activity, k: String, v: String, accentColorRes: Int): LinearLayout =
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
                setTextColor(activity.ultraColor(R.color.ultra_on_surface_variant))
                textSize = 13.5f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(activity).apply {
                text = v
                setTextColor(activity.ultraColor(accentColorRes))
                textSize = 13f
                tag = "font_mono"
            })
        }

    private fun makeDrawerBtn(activity: Activity, label: String, onClick: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            setTextColor(activity.ultraColor(R.color.ultra_on_surface))
            textSize = 13f
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.ultra_pill_selector)
            setPadding(activity.dpPx(16), activity.dpPx(11), activity.dpPx(16), activity.dpPx(11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = activity.dpPx(8) }
            setOnFocusChangeListener { v, f ->
                (v as TextView).setTextColor(
                    if (f) activity.ultraColor(R.color.ultra_on_focus_white)
                    else activity.ultraColor(R.color.ultra_on_surface)
                )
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
