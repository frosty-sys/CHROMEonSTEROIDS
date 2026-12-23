package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RNA_WEBSITE_URL = "https://frosty-sys.github.io/rnatv/"
private const val RNA_HELP_URL = "https://frosty-sys.github.io/rnatv/help/"
private const val RNA_GITHUB_URL = "https://github.com/frosty-sys/rnatv"
private const val RNA_RELEASES_URL = "https://github.com/frosty-sys/rnatv/releases"
private const val RNA_ISSUES_URL = "https://github.com/frosty-sys/rnatv/issues/new/choose"
private const val RNA_SECURITY_URL = "https://github.com/frosty-sys/rnatv/blob/main/SECURITY.md"

@Composable
internal fun RnaTvAboutFullScreenDialog(
    context: Context,
    isMobile: Boolean = false,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        RnaAboutContent(
            context = context,
            isMobile = isMobile,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun RnaAboutContent(
    context: Context,
    isMobile: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val backFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (!isMobile && onDismiss != null) {
            delay(80L)
            runCatching { backFocus.requestFocus() }
        }
    }

    val flavorLabel = if (BuildConfig.IS_FDROID) "F-Droid" else "GitHub"

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF070A12), Color(0xFF0D1322), Color(0xFF070A12))
                )
            )
            .onPreviewKeyEvent { keyEvent ->
                if (!isMobile && keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.key) {
                        Key.DirectionDown -> {
                            if (listState.canScrollForward) {
                                scope.launch { listState.animateScrollBy(180f) }
                            }
                            false
                        }
                        Key.DirectionUp -> {
                            if (listState.canScrollBackward) {
                                scope.launch { listState.animateScrollBy(-180f) }
                            }
                            false
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .testTag(if (isMobile) "mobile_about_screen" else "tv_about_fullscreen")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = if (isMobile) 20.dp else 42.dp,
                vertical = if (isMobile) 20.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (onDismiss != null) {
                        var backFocused by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (backFocused) Color.White else Color(0xFF171C28),
                            border = BorderStroke(
                                width = if (backFocused) 2.dp else 1.dp,
                                color = if (backFocused) Color.White else Color(0x2EFFFFFF)
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .focusRequester(backFocus)
                                .onFocusChanged { backFocused = it.isFocused }
                                .clickable { onDismiss() }
                                .focusable()
                                .testTag("tv_about_back_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Close About",
                                    tint = if (backFocused) Color(0xFF070A12) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                        contentDescription = "RNA. TV Logo",
                        modifier = Modifier.size(if (isMobile) 46.dp else 54.dp)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "RNA. TV",
                            color = Color(0xFFF2F4FC),
                            fontSize = if (isMobile) 24.sp else 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • $flavorLabel • frosty-sys",
                            color = Color(0xFFBAC3FF),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Links grid
            item {
                if (isMobile) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutLinkCard(
                                title = "Website",
                                detail = "frosty-sys.github.io/rnatv",
                                icon = Icons.Default.Language,
                                accent = CyanPrimary,
                                modifier = Modifier.weight(1f).testTag("about_link_website"),
                                onClick = { openAboutUrl(context, RNA_WEBSITE_URL) }
                            )
                            AboutLinkCard(
                                title = "GitHub",
                                detail = "frosty-sys/rnatv",
                                icon = Icons.Default.Code,
                                accent = VioletSecondary,
                                modifier = Modifier.weight(1f).testTag("about_link_github"),
                                onClick = { openAboutUrl(context, RNA_GITHUB_URL) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutLinkCard(
                                title = "Releases",
                                detail = "APKs & checksums",
                                icon = Icons.Default.NewReleases,
                                accent = EmeraldSuccess,
                                modifier = Modifier.weight(1f).testTag("about_link_releases"),
                                onClick = { openAboutUrl(context, RNA_RELEASES_URL) }
                            )
                            AboutLinkCard(
                                title = "Help Center",
                                detail = "Guides & docs",
                                icon = Icons.Default.HelpOutline,
                                accent = CyanPrimary,
                                modifier = Modifier.weight(1f).testTag("about_link_help"),
                                onClick = { openAboutUrl(context, RNA_HELP_URL) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutLinkCard(
                                title = "Issues",
                                detail = "Bug & feature tracker",
                                icon = Icons.Default.BugReport,
                                accent = AmberAccent,
                                modifier = Modifier.weight(1f).testTag("about_link_issues"),
                                onClick = { openAboutUrl(context, RNA_ISSUES_URL) }
                            )
                            AboutLinkCard(
                                title = "Security",
                                detail = "SECURITY.md",
                                icon = Icons.Default.Security,
                                accent = CoralAccent,
                                modifier = Modifier.weight(1f).testTag("about_link_security"),
                                onClick = { openAboutUrl(context, RNA_SECURITY_URL) }
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutLinkCard(
                                title = "Website",
                                detail = "frosty-sys.github.io/rnatv",
                                icon = Icons.Default.Language,
                                accent = CyanPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_website"),
                                onClick = { openAboutUrl(context, RNA_WEBSITE_URL) }
                            )
                            AboutLinkCard(
                                title = "GitHub Repository",
                                detail = "github.com/frosty-sys/rnatv",
                                icon = Icons.Default.Code,
                                accent = VioletSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_github"),
                                onClick = { openAboutUrl(context, RNA_GITHUB_URL) }
                            )
                            AboutLinkCard(
                                title = "Releases & APKs",
                                detail = "SHA-256 verified downloads",
                                icon = Icons.Default.NewReleases,
                                accent = EmeraldSuccess,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_releases"),
                                onClick = { openAboutUrl(context, RNA_RELEASES_URL) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AboutLinkCard(
                                title = "Help Center",
                                detail = "Full guides & documentation",
                                icon = Icons.Default.HelpOutline,
                                accent = CyanPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_help"),
                                onClick = { openAboutUrl(context, RNA_HELP_URL) }
                            )
                            AboutLinkCard(
                                title = "Report an Issue",
                                detail = "GitHub Bug & Feature Tracker",
                                icon = Icons.Default.BugReport,
                                accent = AmberAccent,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_issues"),
                                onClick = { openAboutUrl(context, RNA_ISSUES_URL) }
                            )
                            AboutLinkCard(
                                title = "Security Policy",
                                detail = "Disclosure & hardening notes",
                                icon = Icons.Default.Security,
                                accent = CoralAccent,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("about_link_security"),
                                onClick = { openAboutUrl(context, RNA_SECURITY_URL) }
                            )
                        }
                    }
                }
            }

            // Project & Creator Info
            item {
                AboutInfoSection(
                    title = "Project & Creator",
                    body = buildString {
                        appendLine("• Application: RNA. TV (com.frostysys.rnatv)")
                        appendLine("• Version: ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE}, $flavorLabel)")
                        appendLine("• Creator & Maintainer: frosty-sys (FrostySYS)")
                        appendLine("• Source Repository: https://github.com/frosty-sys/rnatv")
                        appendLine("• Official Website: https://frosty-sys.github.io/rnatv/")
                        appendLine("• Companion Failsafe: RNA Plugin (com.frostysys.rnaplugin) — pure Java, zero external dependencies")
                        append("• Target Platform: Android 6.0+ (API 23–36), Android TV / Google TV / Fire TV / Phones & Tablets")
                    }
                )
            }

            // Capabilities & Architecture
            item {
                AboutInfoSection(
                    title = "Architecture & Privacy",
                    body = buildString {
                        appendLine("• Dual Launcher Engine: Standard Jetpack Compose Material 3 Expressive UI + optional native View Ultra Lite Mode")
                        appendLine("• Built-in Suite: 6-Tab Adblock/PiP Browser, RNA. AI & Free Router, Autonomous Agent, File Explorer (SMB/FTP/LAN), Triggers & Macros, Key Remapper, Wireless ADB, Web Companion (:49215), Xbox/PPSSPP Gamepad Bridge, Screen Recorder, Parental Controls, Screen Time, Slideshow, Ambient Mode, and RNA TV Keyboard IME")
                        appendLine("• Security Hardening: Direct Android Keystore AES-256-GCM encryption (StrongBox → TEE fallback), cloud backup disabled (allowBackup=false), 6-character rotating pairing codes with on-TV approval, 256-bit bearer tokens, strict HTTPS + SHA-256/signing-cert update verification, fail-closed WebView SSL, and password-field privacy in IME & Accessibility")
                        append("• Zero Tracking: No analytics, no ads, no third-party telemetry, no hidden cloud sync")
                    }
                )
            }

            // Open-Source Libraries
            item {
                AboutInfoSection(
                    title = "Open-Source Libraries & Credits",
                    body = buildString {
                        appendLine("• Jetpack Compose, Material 3, AndroidX Core / Lifecycle / Activity / WebKit / Room / RecyclerView — Apache License 2.0")
                        appendLine("• Kotlin Coroutines & Standard Library — Apache License 2.0")
                        appendLine("• OkHttp, Retrofit & Logging Interceptor (Square) — Apache License 2.0")
                        appendLine("• Moshi JSON (Square) — Apache License 2.0")
                        appendLine("• Coil Image Loading — Apache License 2.0")
                        appendLine("• SMBJ (hierynomus) — Apache License 2.0")
                        append("• Special thanks to the open-source Android TV community and contributors")
                    }
                )
            }

            // GNU GPL v3.0 License
            item {
                AboutInfoSection(
                    title = "License — GNU General Public License v3.0 (GPL-3.0)",
                    body = buildString {
                        appendLine("Copyright (C) frosty-sys (FrostySYS) & RNA. TV Contributors.")
                        appendLine()
                        appendLine("This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.")
                        appendLine()
                        appendLine("This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.")
                        appendLine()
                        append("Complete corresponding source code archives and SHA-256 checksums (SHA256SUMS.txt) are published alongside every release at github.com/frosty-sys/rnatv/releases.")
                    }
                )
            }

            if (isMobile) {
                item {
                    Box(modifier = Modifier.height(72.dp))
                }
            }
        }
    }
}

@Composable
private fun AboutLinkCard(
    title: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color.White else Color(0xFF131A2B),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color.White else accent.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .height(68.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) Color(0xFF070A12) else accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (focused) Color(0xFF070A12) else Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = detail,
                    color = if (focused) Color(0xFF334155) else Color(0xFF9AA3B5),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AboutInfoSection(
    title: String,
    body: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (focused) Color(0xFF162038) else Color(0xFF101625),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color(0xFFBAC3FF) else Color(0x20FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = Color(0xFFBAC3FF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                color = Color(0xFFCBD5E1),
                fontSize = 12.5.sp,
                lineHeight = 19.sp
            )
        }
    }
}

private fun openAboutUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}
