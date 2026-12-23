package com.frostysys.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Shared Font Picker popup for both Android TV (D-Pad 2-column grid) and Mobile (touch list).
 * Every font option renders its own name in that font itself and applies immediately across the app.
 */
@Composable
fun AppFontPickerDialog(
    isTv: Boolean,
    isDarkTheme: Boolean = true,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val selectedFontId = AppFontManager.selectedFontId
    val selectedOption = AppFontManager.selectedOption
    val fonts = AppFontManager.allFonts

    val bgSurface = if (isDarkTheme || isTv) Color(0xFF0E1320) else Color(0xFFFFFFFF)
    val itemSurface = if (isDarkTheme || isTv) Color(0xFF151C2E) else Color(0xFFF1F5FA)
    val itemSelectedBg = if (isDarkTheme || isTv) CyanPrimary.copy(alpha = 0.16f) else Color(0xFF0284C7).copy(alpha = 0.12f)
    val borderColor = if (isDarkTheme || isTv) Color(0x22FFFFFF) else Color(0x1A0F172A)
    val accent = if (isDarkTheme || isTv) CyanPrimary else Color(0xFF0284C7)
    val onAccent = if (isDarkTheme || isTv) Color(0xFF041019) else Color.White
    val textPrimary = if (isDarkTheme || isTv) Color(0xFFF8FAFC) else Color(0xFF0B1220)
    val textSecondary = if (isDarkTheme || isTv) Color(0xFF8B98B1) else Color(0xFF475569)

    val selectedIndex = remember(selectedFontId) {
        fonts.indexOfFirst { it.id == selectedFontId }.coerceAtLeast(0)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA604070E))
                .clickable(enabled = !isTv) { onDismiss() }
                .padding(horizontal = if (isTv) 48.dp else 20.dp, vertical = if (isTv) 28.dp else 36.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = bgSurface,
                border = BorderStroke(1.dp, borderColor),
                shadowElevation = if (isTv) 0.dp else 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTv) 780.dp else 520.dp)
                    .fillMaxHeight(if (isTv) 0.88f else 0.84f)
                    .clickable(enabled = false) {}
                    .testTag("app_font_picker_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isTv) 28.dp else 20.dp, vertical = 22.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TextFields,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = "Font",
                                color = textPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isTv) 24.sp else 22.sp,
                                maxLines = 1
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = itemSurface,
                                border = BorderStroke(1.dp, borderColor)
                            ) {
                                Text(
                                    text = selectedOption.displayName,
                                    color = accent,
                                    fontFamily = AppFontManager.getPreviewFontFamily(selectedOption),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (!isTv) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("font_picker_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (isTv) {
                        val gridState = rememberLazyGridState()
                        val initialFocusRequester = remember { FocusRequester() }

                        LaunchedEffect(Unit) {
                            if (selectedIndex > 0) {
                                gridState.scrollToItem((selectedIndex - 2).coerceAtLeast(0))
                            }
                            runCatching { initialFocusRequester.requestFocus() }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("tv_font_picker_grid")
                        ) {
                            items(fonts, key = { it.id }) { option ->
                                val isSelected = option.id == selectedFontId
                                val previewFamily = remember(option.id) {
                                    AppFontManager.getPreviewFontFamily(option)
                                }
                                var isFocused by remember { mutableStateOf(false) }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = when {
                                        isFocused -> Color.White
                                        isSelected -> itemSelectedBg
                                        else -> itemSurface
                                    },
                                    border = BorderStroke(
                                        width = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 1.dp,
                                        color = when {
                                            isFocused -> accent
                                            isSelected -> accent
                                            else -> borderColor
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 58.dp)
                                        .then(
                                            if (option.id == selectedFontId) {
                                                Modifier.focusRequester(initialFocusRequester)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .onFocusChanged { isFocused = it.isFocused }
                                        .clickable {
                                            AppFontManager.selectFont(context, option.id)
                                        }
                                        .focusable()
                                        .testTag("font_option_${option.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = option.displayName,
                                            color = if (isFocused) Color(0xFF0A0E17) else textPrimary,
                                            fontFamily = previewFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 19.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isFocused) Color(0xFF0A0E17) else accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = if (isFocused) Color.White else onAccent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val listState = rememberLazyListState()

                        LaunchedEffect(Unit) {
                            if (selectedIndex > 0) {
                                listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
                            }
                        }

                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("mobile_font_picker_list")
                        ) {
                            items(fonts, key = { it.id }) { option ->
                                val isSelected = option.id == selectedFontId
                                val previewFamily = remember(option.id) {
                                    AppFontManager.getPreviewFontFamily(option)
                                }

                                Surface(
                                    onClick = {
                                        AppFontManager.selectFont(context, option.id)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) itemSelectedBg else itemSurface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accent else borderColor
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .testTag("font_option_${option.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = option.displayName,
                                            color = textPrimary,
                                            fontFamily = previewFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 19.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = onAccent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Footer Done Button (D-Pad focusable on TV too)
                    var doneFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (doneFocused) Color.White else accent,
                            contentColor = if (doneFocused) Color(0xFF0A0E17) else onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .onFocusChanged { doneFocused = it.isFocused }
                            .testTag("font_picker_done_btn")
                    ) {
                        Text(
                            text = "Done",
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}
