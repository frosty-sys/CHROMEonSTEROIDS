package com.frostysys.ui.tv

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.VioletSecondary

const val KEY_SMART_RECOMMENDATIONS_ENABLED = "show_smart_recommendations_v1"

data class TvSmartRecommendationsResult(
    val bucket: TvDayTimeBucket,
    val suggestedApps: List<UnifiedLauncherApp>,
    val suggestedWallpaperUri: String,
    val suggestedWallpaperTitle: String
)

object TvSmartRecommendationsEngine {

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(
            com.frostysys.RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean(KEY_SMART_RECOMMENDATIONS_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(
            com.frostysys.RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit().putBoolean(KEY_SMART_RECOMMENDATIONS_ENABLED, enabled).apply()
    }

    fun computeRecommendations(
        context: Context,
        allApps: List<UnifiedLauncherApp>
    ): TvSmartRecommendationsResult {
        val bucket = TvDayTimeBucket.current()
        val topPkgs = TvScreenTimeEngine.getTopPackagesForTimeOfDay(context, bucket = bucket, limit = 4)

        val matchedApps = mutableListOf<UnifiedLauncherApp>()
        topPkgs.forEach { pkg ->
            val found = allApps.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) }
            if (found != null && matchedApps.none { it.uniqueKey == found.uniqueKey }) {
                matchedApps.add(found)
            }
        }
        if (matchedApps.isEmpty()) {
            matchedApps.addAll(
                allApps
                    .filter { it.lastUsedTimestamp > 0L }
                    .sortedByDescending { it.lastUsedTimestamp }
                    .take(3)
            )
        }

        val wpIdx = when (bucket) {
            TvDayTimeBucket.MORNING -> 0
            TvDayTimeBucket.AFTERNOON -> 1
            TvDayTimeBucket.EVENING -> 2
            TvDayTimeBucket.NIGHT -> 3
        }
        val wpUri = PRESET_WALLPAPER_ASSET_URIS.getOrElse(wpIdx) { PRESET_WALLPAPER_ASSET_URIS.first() }
        val wpTitle = when (bucket) {
            TvDayTimeBucket.MORNING -> "Morning Look"
            TvDayTimeBucket.AFTERNOON -> "Afternoon Look"
            TvDayTimeBucket.EVENING -> "Evening Look"
            TvDayTimeBucket.NIGHT -> "Night Look"
        }
        return TvSmartRecommendationsResult(
            bucket = bucket,
            suggestedApps = matchedApps.take(4),
            suggestedWallpaperUri = wpUri,
            suggestedWallpaperTitle = wpTitle
        )
    }
}

@Composable
fun TvSmartRecommendationsStrip(
    recommendations: TvSmartRecommendationsResult,
    isUltraMode: Boolean,
    firstSmartFocusRequester: FocusRequester,
    attachFirstContentFocus: Boolean = false,
    firstContentFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onLaunchApp: (UnifiedLauncherApp) -> Unit,
    onApplyWallpaper: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("tv_smart_recommendations_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = VioletSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "${recommendations.bucket.label} Picks",
                color = if (isUltraMode) Color(0xFFF3F5FC) else Color(0xFFF2F3FA),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 38.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(recommendations.suggestedApps, key = { _, app -> "smart_${app.uniqueKey}" }) { idx, app ->
                var focused by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (focused) Color.White else if (isUltraMode) Color(0xFF141824) else Color(0xCC161C2E),
                    border = BorderStroke(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) CyanPrimary else Color(0x30FFFFFF)
                    ),
                    modifier = Modifier
                        .height(50.dp)
                        .then(
                            if (idx == 0) {
                                Modifier
                                    .focusRequester(firstSmartFocusRequester)
                                    .then(
                                        if (attachFirstContentFocus && firstContentFocusRequester != null) {
                                            Modifier.focusRequester(firstContentFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                            } else Modifier
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { ev ->
                            if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                when (ev.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_UP -> runCatching { upFocusRequester.requestFocus() }.isSuccess
                                    KeyEvent.KEYCODE_DPAD_DOWN -> runCatching { downFocusRequester.requestFocus() }.isSuccess
                                    else -> false
                                }
                            } else false
                        }
                        .clickable { onLaunchApp(app) }
                        .focusable()
                        .testTag("smart_rec_app_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        val bmp = app.cachedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = app.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = app.title,
                                tint = if (focused) Color(0xFF10131C) else CyanPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = app.title,
                            color = if (focused) Color(0xFF10131C) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "smart_wallpaper_suggestion") {
                var wpFocused by remember { mutableStateOf(false) }
                val isFirst = recommendations.suggestedApps.isEmpty()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (wpFocused) Color.White else if (isUltraMode) Color(0xFF141824) else Color(0xCC181C30),
                    border = BorderStroke(
                        width = if (wpFocused) 2.dp else 1.dp,
                        color = if (wpFocused) VioletSecondary else VioletSecondary.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .height(50.dp)
                        .then(
                            if (isFirst) {
                                Modifier
                                    .focusRequester(firstSmartFocusRequester)
                                    .then(
                                        if (attachFirstContentFocus && firstContentFocusRequester != null) {
                                            Modifier.focusRequester(firstContentFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                            } else Modifier
                        )
                        .onFocusChanged { wpFocused = it.isFocused }
                        .onPreviewKeyEvent { ev ->
                            if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                when (ev.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_UP -> runCatching { upFocusRequester.requestFocus() }.isSuccess
                                    KeyEvent.KEYCODE_DPAD_DOWN -> runCatching { downFocusRequester.requestFocus() }.isSuccess
                                    else -> false
                                }
                            } else false
                        }
                        .clickable { onApplyWallpaper(recommendations.suggestedWallpaperUri) }
                        .focusable()
                        .testTag("smart_rec_wallpaper_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        if (!isUltraMode) {
                            AsyncImage(
                                model = recommendations.suggestedWallpaperUri,
                                contentDescription = recommendations.suggestedWallpaperTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Wallpaper,
                                contentDescription = recommendations.suggestedWallpaperTitle,
                                tint = if (wpFocused) Color(0xFF10131C) else VioletSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = recommendations.suggestedWallpaperTitle,
                            color = if (wpFocused) Color(0xFF10131C) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
