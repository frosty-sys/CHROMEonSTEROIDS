package com.frostysys.ui.tv

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AiMgrBg = Color(0xFF141620)
private val AiMgrSidebar = Color(0xFF1A1C28)
private val AiMgrCard = Color(0xFF1C2030)
private val AiMgrBorder = Color(0x28FFFFFF)
private val AiMgrCyan = Color(0xFF38BDF8)
private val AiMgrEmerald = Color(0xFF22C55E)
private val AiMgrAmber = Color(0xFFF59E0B)
private val AiMgrViolet = Color(0xFFA855F7)
private val AiMgrRed = Color(0xFFEF4444)
private val AiMgrMuted = Color(0xFF94A3B8)

private data class AiMgrTab(
    val index: Int,
    val title: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun RnaAiManagerDialog(
    context: Context,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val configVersion by RnaFreeAiRouter.configVersion.collectAsState()
    val mgrRevision by RnaAiManagerPrefs.revision.collectAsState()

    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var showFallbackManager by remember { mutableStateOf(false) }
    var showUsageMetrics by remember { mutableStateOf(false) }
    var showAddAiApi by remember { mutableStateOf(false) }
    var showSingleModelPicker by remember { mutableStateOf(false) }
    var pendingSandBaseWarningModelId by remember { mutableStateOf<String?>(null) }

    val fallbackDisabled = remember(configVersion) { RnaFreeAiRouter.isFallbackChainDisabled(context) }
    val singleModelOverrideId = remember(configVersion) { RnaFreeAiRouter.getSingleModelOverrideId(context) }
    val allModels = remember(configVersion, mgrRevision) { RnaFreeAiRouter.getAllModelsWithRuntimeState(context) }
    val usageLogsCount = remember(configVersion) { RnaFreeAiRouter.getUsageLogs(context).size }
    val showFullModelName = remember(mgrRevision) { RnaAiManagerPrefs.isShowFullModelNameEnabled(context) }
    val saveAdbChats = remember(mgrRevision) { RnaAiManagerPrefs.isSaveAdbAgentChatsEnabled(context) }
    val callAllFree = remember(mgrRevision) { RnaAiManagerPrefs.isCallAllFreeModelsEnabled(context) }
    val liveStreaming = remember(mgrRevision) { RnaAiManagerPrefs.isLiveTextStreamingEnabled(context) }

    val tabs = remember {
        listOf(
            AiMgrTab(0, "Home", Icons.Default.Home, AiMgrCyan),
            AiMgrTab(1, "Models & Keys", Icons.Default.Key, AiMgrEmerald),
            AiMgrTab(2, "Prompts", Icons.Default.Description, AiMgrViolet),
            AiMgrTab(3, "Behavior", Icons.Default.Tune, AiMgrAmber)
        )
    }

    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { closeFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = AiMgrBg,
            border = BorderStroke(1.dp, AiMgrBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.90f)
                .testTag("rna_ai_manager_dialog")
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // LEFT SIDEBAR — exact same design language as TvControlPanelDialog
                Column(
                    modifier = Modifier
                        .width(276.dp)
                        .fillMaxHeight()
                        .background(AiMgrSidebar)
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    var closeFocused by remember { mutableStateOf(false) }
                    val closeScale by animateFloatPerf(
                        targetValue = if (closeFocused && !TvPerformanceMode.animationsDisabled) 1.12f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "ai_mgr_close_scale"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = AiMgrCyan.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, AiMgrCyan),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = AiMgrCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = "AI Manager",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (closeFocused) AiMgrRed else Color(0xFF252838),
                            border = BorderStroke(
                                width = if (closeFocused) 2.dp else 1.dp,
                                color = if (closeFocused) Color.White else Color(0x38FFFFFF)
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .scale(closeScale)
                                .focusRequester(closeFocus)
                                .onFocusChanged { closeFocused = it.isFocused }
                                .focusable()
                                .clickable { onDismiss() }
                                .testTag("ai_manager_close_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close AI Manager",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    tabs.forEach { tab ->
                        var tabFocused by remember { mutableStateOf(false) }
                        val isSelected = selectedTab == tab.index
                        val scale by animateFloatPerf(
                            targetValue = if (tabFocused && !TvPerformanceMode.animationsDisabled) 1.03f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "ai_mgr_tab_scale"
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                tabFocused -> Color.White
                                isSelected -> tab.accent.copy(alpha = 0.20f)
                                else -> Color.Transparent
                            },
                            border = BorderStroke(
                                width = if (tabFocused) 2.dp else if (isSelected) 1.5.dp else 0.dp,
                                color = when {
                                    tabFocused -> Color.White
                                    isSelected -> tab.accent
                                    else -> Color.Transparent
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .scale(scale)
                                .onFocusChanged { tabFocused = it.isFocused }
                                .clickable { selectedTab = tab.index }
                                .focusable()
                                .testTag("ai_manager_tab_${tab.index}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = when {
                                        tabFocused -> Color(0xFF10131C)
                                        isSelected -> tab.accent
                                        else -> Color(0xFF9E9FAF)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = tab.title,
                                    color = when {
                                        tabFocused -> Color(0xFF10131C)
                                        isSelected -> Color.White
                                        else -> Color(0xFFC7C8D8)
                                    },
                                    fontWeight = if (isSelected || tabFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                // RIGHT CONTENT PANE
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 28.dp, vertical = 24.dp)
                ) {
                    val activeTab = tabs.getOrElse(selectedTab) { tabs.first() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(activeTab.icon, contentDescription = null, tint = activeTab.accent, modifier = Modifier.size(24.dp))
                            Text(
                                text = activeTab.title,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AiMgrCard,
                            border = BorderStroke(1.dp, AiMgrBorder)
                        ) {
                            Text(
                                text = "${allModels.count { it.enabled }} active",
                                color = AiMgrEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> AiManagerHomeTab(
                            context = context,
                            fallbackDisabled = fallbackDisabled,
                            singleModelOverrideId = singleModelOverrideId,
                            allModels = allModels,
                            usageLogsCount = usageLogsCount,
                            showFullModelName = showFullModelName,
                            saveAdbChats = saveAdbChats,
                            onOpenSingleModelPicker = { showSingleModelPicker = true },
                            onOpenFallbackManager = { showFallbackManager = true },
                            onOpenUsageMetrics = { showUsageMetrics = true }
                        )
                        1 -> AiManagerModelsAndKeysTab(
                            context = context,
                            allModels = allModels,
                            scope = scope,
                            onOpenAddAiApi = { showAddAiApi = true },
                            onRequestSandBaseWarning = { pendingSandBaseWarningModelId = it }
                        )
                        2 -> AiManagerPromptsTab(
                            context = context,
                            mgrRevision = mgrRevision
                        )
                        3 -> AiManagerBehaviorTab(
                            context = context,
                            callAllFree = callAllFree,
                            liveStreaming = liveStreaming
                        )
                    }
                }
            }
        }
    }

    if (showFallbackManager) {
        FreeAiFallbackManagerDialog(
            context = context,
            onDismiss = { showFallbackManager = false }
        )
    }
    if (showUsageMetrics) {
        AiUsageInfoDialog(
            context = context,
            onDismiss = { showUsageMetrics = false }
        )
    }
    if (showAddAiApi) {
        AddAiApiDialog(
            context = context,
            isMobileCompanion = false,
            onDismiss = { showAddAiApi = false }
        )
    }
    if (showSingleModelPicker) {
        SingleModelOverrideDialog(
            context = context,
            onDismiss = { showSingleModelPicker = false }
        )
    }
    pendingSandBaseWarningModelId?.let { warnId ->
        SandBaseRateLimitWarningDialog(
            onConfirm = {
                RnaFreeAiRouter.setModelEnabled(context, warnId, true)
                pendingSandBaseWarningModelId = null
            },
            onDismiss = { pendingSandBaseWarningModelId = null }
        )
    }
}

@Composable
private fun AiManagerHomeTab(
    context: Context,
    fallbackDisabled: Boolean,
    singleModelOverrideId: String,
    allModels: List<FreeAiModelRuntimeState>,
    usageLogsCount: Int,
    showFullModelName: Boolean,
    saveAdbChats: Boolean,
    onOpenSingleModelPicker: () -> Unit,
    onOpenFallbackManager: () -> Unit,
    onOpenUsageMetrics: () -> Unit
) {
    val activeSingleSpec = remember(allModels, singleModelOverrideId) {
        allModels.firstOrNull { it.spec.id == singleModelOverrideId }?.spec
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // 1. Disable Fallback Chain toggle
        item {
            AiMgrToggleCard(
                title = "Disable Fallback Chain",
                checked = fallbackDisabled,
                accent = AiMgrAmber,
                testTag = "ai_mgr_disable_fallback_toggle",
                onCheckedChange = { disable ->
                    if (disable) {
                        val firstId = singleModelOverrideId.ifBlank {
                            allModels.firstOrNull { it.enabled }?.spec?.id ?: allModels.firstOrNull()?.spec?.id.orEmpty()
                        }
                        if (firstId.isNotBlank()) {
                            RnaFreeAiRouter.setSingleModelOverride(context, firstId)
                        }
                    } else {
                        RnaFreeAiRouter.setSingleModelOverride(context, null)
                    }
                }
            )
        }

        // 2. When disabled -> Choose Model; When enabled -> Manage Fallback Chain
        item {
            if (fallbackDisabled) {
                AiMgrActionCard(
                    title = "Choose Model",
                    badge = activeSingleSpec?.let { "${it.displayName} (${it.provider})" } ?: "Select model",
                    icon = Icons.Default.Tune,
                    accent = AiMgrAmber,
                    testTag = "ai_mgr_choose_single_model_btn",
                    onClick = onOpenSingleModelPicker
                )
            } else {
                AiMgrActionCard(
                    title = "Manage Fallback Chain",
                    badge = "${allModels.count { it.enabled }} / ${allModels.size}",
                    icon = Icons.Default.AutoAwesome,
                    accent = AiMgrCyan,
                    testTag = "ai_mgr_open_fallback_chain_btn",
                    onClick = onOpenFallbackManager
                )
            }
        }

        // 3. Open AI Usage Metrics (reuses existing AiUsageInfoDialog)
        item {
            AiMgrActionCard(
                title = "Open AI Usage Metrics",
                badge = "$usageLogsCount calls",
                icon = Icons.Default.Analytics,
                accent = AiMgrEmerald,
                testTag = "ai_mgr_open_usage_metrics_btn",
                onClick = onOpenUsageMetrics
            )
        }

        // 4. Show Full Model Name in AI apps
        item {
            AiMgrToggleCard(
                title = "Show Full Model Name",
                checked = showFullModelName,
                accent = AiMgrCyan,
                testTag = "ai_mgr_show_full_model_name_toggle",
                onCheckedChange = { RnaAiManagerPrefs.setShowFullModelNameEnabled(context, it) }
            )
        }

        // 5. Save Conversations with ADB Agent
        item {
            AiMgrToggleCard(
                title = "Save ADB Agent Conversations",
                checked = saveAdbChats,
                accent = AiMgrViolet,
                testTag = "ai_mgr_save_adb_chats_toggle",
                onCheckedChange = { RnaAiManagerPrefs.setSaveAdbAgentChatsEnabled(context, it) }
            )
        }
    }
}

@Composable
private fun AiManagerModelsAndKeysTab(
    context: Context,
    allModels: List<FreeAiModelRuntimeState>,
    scope: kotlinx.coroutines.CoroutineScope,
    onOpenAddAiApi: () -> Unit,
    onRequestSandBaseWarning: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }
    var revealGoogle by remember { mutableStateOf(false) }
    var revealSandBase by remember { mutableStateOf(false) }
    var revealCustom by remember { mutableStateOf(false) }

    val googleKey = RnaFreeAiRouter.getUserGeminiApiKey(context)
    val sandBaseKey = RnaFreeAiRouter.getSandBaseApiKey(context)
    val customUrl = RnaFreeAiRouter.getCustomOpenAiEndpoint(context)
    val customKey = RnaFreeAiRouter.getCustomOpenAiApiKey(context)

    val filteredModels = remember(allModels, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allModels
        else allModels.filter {
            it.spec.displayName.contains(q, ignoreCase = true) ||
                it.spec.provider.contains(q, ignoreCase = true) ||
                it.spec.openAiModelId.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Top Action Row: Add AI API + Re-fetch AI Model Names
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onOpenAddAiApi,
                colors = ButtonDefaults.buttonColors(containerColor = AiMgrEmerald, contentColor = Color(0xFF071A0E)),
                modifier = Modifier.testTag("ai_mgr_add_api_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add AI API", fontWeight = FontWeight.ExtraBold)
            }
            OutlinedButton(
                enabled = !isRefreshing,
                onClick = {
                    scope.launch {
                        isRefreshing = true
                        RnaFreeAiRouter.preWarmProviderCatalogs(context)
                        var updatedCount = 0
                        if (googleKey.isNotBlank()) {
                            RnaFreeAiRouter.fetchGoogleModels(googleKey).onSuccess {
                                RnaFreeAiRouter.saveGoogleFetchedModels(context, it)
                                updatedCount += it.size
                            }
                        }
                        if (sandBaseKey.isNotBlank()) {
                            RnaFreeAiRouter.fetchSandBaseModels(sandBaseKey).onSuccess {
                                RnaFreeAiRouter.saveSandBaseApiKey(context, sandBaseKey, it)
                                updatedCount += it.size
                            }
                        }
                        if (customUrl.isNotBlank()) {
                            RnaFreeAiRouter.fetchCustomOpenAiModels(customUrl, customKey).onSuccess { ids ->
                                if (ids.isNotEmpty()) {
                                    RnaFreeAiRouter.saveCustomOpenAiConfig(context, customUrl, customKey, ids)
                                    updatedCount += ids.size
                                }
                            }
                        }
                        delay(500L)
                        isRefreshing = false
                        val msg = if (updatedCount > 0) "Refreshed $updatedCount API models" else "Model catalogs refreshed"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                border = BorderStroke(1.dp, AiMgrCyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AiMgrCyan),
                modifier = Modifier.testTag("ai_mgr_refetch_models_btn")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AiMgrCyan)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Re-fetch Models", fontWeight = FontWeight.Bold)
            }
        }

        // Entered API Keys
        if (googleKey.isNotBlank() || sandBaseKey.isNotBlank() || customUrl.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("API Keys", color = AiMgrMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (sandBaseKey.isNotBlank()) {
                    AiMgrApiKeyRow(
                        label = "SandBase",
                        keyValue = sandBaseKey,
                        revealed = revealSandBase,
                        accent = AiMgrEmerald,
                        onToggleReveal = { revealSandBase = !revealSandBase },
                        onDelete = { RnaFreeAiRouter.saveSandBaseApiKey(context, "") }
                    )
                }
                if (googleKey.isNotBlank()) {
                    AiMgrApiKeyRow(
                        label = "Google",
                        keyValue = googleKey,
                        revealed = revealGoogle,
                        accent = AiMgrViolet,
                        onToggleReveal = { revealGoogle = !revealGoogle },
                        onDelete = { RnaFreeAiRouter.saveUserGeminiApiKey(context, "", autoActivate = false) }
                    )
                }
                if (customUrl.isNotBlank()) {
                    AiMgrApiKeyRow(
                        label = "Custom OpenAI · $customUrl",
                        keyValue = customKey.ifBlank { "(No key)" },
                        revealed = revealCustom,
                        accent = AiMgrCyan,
                        onToggleReveal = { revealCustom = !revealCustom },
                        onDelete = { RnaFreeAiRouter.saveCustomOpenAiConfig(context, "", "", emptyList()) }
                    )
                }
            }
        }

        // Search models
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AiMgrMuted, modifier = Modifier.size(18.dp)) },
            placeholder = { Text("Search models...", color = AiMgrMuted, fontSize = 13.sp) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AiMgrCyan,
                unfocusedBorderColor = AiMgrBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_mgr_models_search_input")
        )

        // Models List with Toggles
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(filteredModels, key = { it.spec.id }) { state ->
                val spec = state.spec
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AiMgrCard,
                    border = BorderStroke(1.dp, AiMgrBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.displayName,
                                color = if (state.enabled) Color.White else AiMgrMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${spec.provider} · ${spec.openAiModelId}",
                                color = AiMgrMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = state.enabled,
                            enabled = !state.disabledByProvider,
                            onCheckedChange = { next ->
                                if (next && RnaFreeAiRouter.isSandBaseWarningRequired(spec)) {
                                    onRequestSandBaseWarning(spec.id)
                                } else {
                                    RnaFreeAiRouter.setModelEnabled(context, spec.id, next)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AiMgrEmerald
                            ),
                            modifier = Modifier.testTag("ai_mgr_model_switch_${spec.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMgrApiKeyRow(
    label: String,
    keyValue: String,
    revealed: Boolean,
    accent: Color,
    onToggleReveal: () -> Unit,
    onDelete: () -> Unit
) {
    val displayValue = if (revealed || keyValue == "(No key)") {
        keyValue
    } else if (keyValue.length > 8) {
        "${keyValue.take(4)}••••••••${keyValue.takeLast(4)}"
    } else {
        "••••••••"
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AiMgrCard,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    displayValue,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleReveal) {
                Icon(
                    imageVector = if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (revealed) "Hide key" else "Show key",
                    tint = Color.White
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete key", tint = AiMgrRed)
            }
        }
    }
}

@Composable
private fun AiManagerPromptsTab(
    context: Context,
    mgrRevision: Long
) {
    var activeTarget by remember { mutableStateOf(AiPromptTarget.CHAT) }
    val parts = remember(activeTarget) { RnaAiManagerPrefs.getPromptParts(activeTarget) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiPromptTarget.entries.forEach { target ->
                    val selected = activeTarget == target
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AiMgrViolet.copy(alpha = 0.25f) else AiMgrCard,
                        border = BorderStroke(1.dp, if (selected) AiMgrViolet else AiMgrBorder),
                        modifier = Modifier
                            .clickable { activeTarget = target }
                            .focusable()
                            .testTag("ai_mgr_prompt_target_${target.id}")
                    ) {
                        Text(
                            text = target.label,
                            color = if (selected) Color.White else AiMgrMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    RnaAiManagerPrefs.resetAllPrompts(context, activeTarget)
                    Toast.makeText(context, "${activeTarget.label} prompts reset", Toast.LENGTH_SHORT).show()
                },
                border = BorderStroke(1.dp, AiMgrAmber),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AiMgrAmber),
                modifier = Modifier.testTag("ai_mgr_prompt_reset_all_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset All", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(parts, key = { "${activeTarget.id}_${it.key}_$mgrRevision" }) { part ->
                var draft by remember(part.key, mgrRevision) {
                    mutableStateOf(RnaAiManagerPrefs.getPromptPart(context, part.key, part.defaultText))
                }
                val isModified = RnaAiManagerPrefs.isPromptPartModified(context, activeTarget, part.key)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AiMgrCard,
                        border = BorderStroke(1.dp, if (isModified) AiMgrViolet.copy(alpha = 0.7f) else AiMgrBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = part.label,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = {
                                            RnaAiManagerPrefs.setPromptPart(context, part.key, draft)
                                            Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp), tint = AiMgrEmerald)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save", color = AiMgrEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    TextButton(
                                        onClick = {
                                            RnaAiManagerPrefs.resetPromptPart(context, part.key)
                                            draft = part.defaultText
                                        }
                                    ) {
                                        Text("Reset", color = AiMgrAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                minLines = 3,
                                maxLines = 8,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AiMgrViolet,
                                    unfocusedBorderColor = AiMgrBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    part.injectedAfterLabel?.let { injectedLabel ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF10202C),
                            border = BorderStroke(1.dp, AiMgrCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = injectedLabel,
                                color = AiMgrCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiManagerBehaviorTab(
    context: Context,
    callAllFree: Boolean,
    liveStreaming: Boolean
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AiMgrToggleCard(
                title = "Call all free models",
                checked = callAllFree,
                accent = AiMgrAmber,
                testTag = "ai_mgr_call_all_free_toggle",
                onCheckedChange = { RnaAiManagerPrefs.setCallAllFreeModelsEnabled(context, it) }
            )
        }
        item {
            AiMgrToggleCard(
                title = "Text streaming live",
                checked = liveStreaming,
                accent = AiMgrCyan,
                testTag = "ai_mgr_live_streaming_toggle",
                onCheckedChange = { RnaAiManagerPrefs.setLiveTextStreamingEnabled(context, it) }
            )
        }
    }
}

@Composable
private fun AiMgrToggleCard(
    title: String,
    checked: Boolean,
    accent: Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color(0xFF252A3D) else AiMgrCard,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) accent else AiMgrBorder),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent
                )
            )
        }
    }
}

@Composable
private fun AiMgrActionCard(
    title: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color(0xFF252A3D) else AiMgrCard,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) accent else AiMgrBorder),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(
                text = badge,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
