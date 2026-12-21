package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val AiDialogBg = Color(0xFF141826)
private val AiDialogCard = Color(0xFF1C2236)
private val AiDialogBorder = Color(0x33FFFFFF)
private val AiAccentCyan = Color(0xFF38BDF8)
private val AiGreenRecommended = Color(0xFF22C55E)
private val AiAmber = Color(0xFFF59E0B)
private val AiPurple = Color(0xFFC084FC)
private val AiMuted = Color(0xFFAAB4CF)

private enum class AddAiApiStep {
    PICKER,
    GOOGLE,
    SANDBASE,
    CUSTOM_OPENAI
}

@Composable
fun SandBaseRateLimitWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = AiDialogBg,
            border = BorderStroke(1.5.dp, AiAmber.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "SandBase Model Notice",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Text(
                    text = RnaFreeAiRouter.SANDBASE_RATE_LIMIT_WARNING,
                    color = Color(0xFFE2E8F0),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("sandbase_warning_cancel_btn")
                    ) {
                        Text("Cancel", color = AiMuted, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AiAmber,
                            contentColor = Color(0xFF10131C)
                        ),
                        modifier = Modifier.testTag("sandbase_warning_confirm_btn")
                    ) {
                        Text("Enable", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
fun SingleModelOverrideDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    val configVersion by RnaFreeAiRouter.configVersion.collectAsState()
    val allStates = remember(configVersion) {
        RnaFreeAiRouter.getAllModelsWithRuntimeState(context)
    }
    val overrideActive = remember(configVersion) {
        RnaFreeAiRouter.isFallbackChainDisabled(context)
    }
    val currentOverrideId = remember(configVersion) {
        RnaFreeAiRouter.getSingleModelOverrideId(context)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AiDialogBg,
            border = BorderStroke(1.5.dp, AiAccentCyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Disable fallback chain and use only",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("single_model_override_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                if (overrideActive) {
                    OutlinedButton(
                        onClick = {
                            RnaFreeAiRouter.setSingleModelOverride(context, null)
                            Toast.makeText(context, "Fallback chain re-enabled", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, AiGreenRecommended),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AiGreenRecommended),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reenable_fallback_chain_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Re-enable Fallback Chain", fontWeight = FontWeight.Bold)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allStates, key = { it.spec.id }) { state ->
                        val isSelected = overrideActive && currentOverrideId == state.spec.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) AiAccentCyan.copy(alpha = 0.22f) else AiDialogCard,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) AiAccentCyan else AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    RnaFreeAiRouter.setSingleModelOverride(context, state.spec.id)
                                    Toast.makeText(
                                        context,
                                        "Using only ${state.spec.displayName}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                                .testTag("single_model_option_${state.spec.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.spec.displayName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${state.spec.provider} • ${state.spec.openAiModelId}",
                                        color = AiMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = AiAccentCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddAiApiDialog(
    context: Context,
    isMobileCompanion: Boolean = false,
    onSendConfigToTv: ((JSONObject) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(AddAiApiStep.PICKER) }

    // Google state
    var googleKey by remember { mutableStateOf(RnaFreeAiRouter.getUserGeminiApiKey(context)) }
    var googleModels by remember { mutableStateOf<List<FreeAiModelSpec>>(emptyList()) }
    var googleFetching by remember { mutableStateOf(false) }
    var googleStatus by remember { mutableStateOf<String?>(null) }

    // SandBase state
    var sandBaseKey by remember { mutableStateOf(RnaFreeAiRouter.getSandBaseApiKey(context)) }
    var sandBaseModels by remember { mutableStateOf<List<FreeAiModelSpec>>(emptyList()) }
    var sandBaseFetching by remember { mutableStateOf(false) }
    var sandBaseStatus by remember { mutableStateOf<String?>(null) }

    // Custom OpenAI state
    var customUrl by remember { mutableStateOf(RnaFreeAiRouter.getCustomOpenAiEndpoint(context)) }
    var customKey by remember { mutableStateOf(RnaFreeAiRouter.getCustomOpenAiApiKey(context)) }
    var customFetchedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var customSelectedIds by remember {
        mutableStateOf(
            RnaFreeAiRouter.getCustomOpenAiModels(context).map { it.openAiModelId }.toSet()
        )
    }
    var customManualModels by remember { mutableStateOf("") }
    var customFetching by remember { mutableStateOf(false) }
    var customStatus by remember { mutableStateOf<String?>(null) }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, url, Toast.LENGTH_LONG).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = AiDialogBg,
            border = BorderStroke(1.5.dp, AiAccentCyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (step != AddAiApiStep.PICKER) {
                            IconButton(
                                onClick = { step = AddAiApiStep.PICKER },
                                modifier = Modifier.testTag("add_ai_api_back_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                        } else {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                tint = AiAccentCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = when (step) {
                                AddAiApiStep.PICKER -> "Add AI API"
                                AddAiApiStep.GOOGLE -> "Google"
                                AddAiApiStep.SANDBASE -> "SandBase"
                                AddAiApiStep.CUSTOM_OPENAI -> "Custom OpenAI Endpoint"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("add_ai_api_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                when (step) {
                    AddAiApiStep.PICKER -> {
                        // 1. SandBase (Recommended green badge + exact subtext)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AiDialogCard,
                            border = BorderStroke(1.5.dp, AiGreenRecommended.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { step = AddAiApiStep.SANDBASE }
                                .testTag("add_ai_provider_sandbase")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SandBase",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = AiGreenRecommended
                                    ) {
                                        Text(
                                            text = "Recommended",
                                            color = Color(0xFF071A0E),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.75f)
                                    )
                                }
                                Text(
                                    text = RnaFreeAiRouter.SANDBASE_PROVIDER_SUBTEXT,
                                    color = AiMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 2. Google (exact subtext)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AiDialogCard,
                            border = BorderStroke(1.dp, AiPurple.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { step = AddAiApiStep.GOOGLE }
                                .testTag("add_ai_provider_google")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Google",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.75f)
                                    )
                                }
                                Text(
                                    text = RnaFreeAiRouter.GOOGLE_PROVIDER_SUBTEXT,
                                    color = AiMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 3. Custom OpenAI Endpoint (NO subtext)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AiDialogCard,
                            border = BorderStroke(1.dp, AiAccentCyan.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { step = AddAiApiStep.CUSTOM_OPENAI }
                                .testTag("add_ai_provider_custom_openai")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Custom OpenAI Endpoint",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }

                    AddAiApiStep.GOOGLE -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AiDialogCard,
                            border = BorderStroke(1.dp, AiDialogBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("1. Open Google AI Studio's API page.", color = Color.White, fontSize = 13.sp)
                                Text("2. Choose Create a project if no project exists.", color = Color.White, fontSize = 13.sp)
                                Text("3. Create an API key, copy it, and paste it below.", color = Color.White, fontSize = 13.sp)
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { openExternalUrl(RnaFreeAiRouter.GOOGLE_AI_STUDIO_URL) },
                                    border = BorderStroke(1.dp, AiPurple),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AiPurple),
                                    modifier = Modifier.testTag("google_open_studio_btn")
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Google AI Studio", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = googleKey,
                            onValueChange = { googleKey = it },
                            singleLine = true,
                            label = { Text("Google API Key", color = AiMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AiPurple,
                                unfocusedBorderColor = AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_ai_google_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = !googleFetching && googleKey.isNotBlank(),
                                onClick = {
                                    scope.launch {
                                        googleFetching = true
                                        googleStatus = null
                                        val res = RnaFreeAiRouter.fetchGoogleModels(googleKey)
                                        googleFetching = false
                                        res.onSuccess { list ->
                                            googleModels = list
                                            googleStatus = "Fetched ${list.size} models"
                                        }.onFailure { err ->
                                            googleStatus = err.message ?: "Fetch failed"
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("google_fetch_models_btn")
                            ) {
                                if (googleFetching) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AiPurple)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Models")
                            }
                            googleStatus?.let { msg ->
                                Text(msg, color = AiMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (RnaFreeAiRouter.getUserGeminiApiKey(context).isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        googleKey = ""
                                        RnaFreeAiRouter.saveUserGeminiApiKey(context, "", autoActivate = false)
                                        if (isMobileCompanion) {
                                            onSendConfigToTv?.invoke(
                                                JSONObject().put("provider", "google").put("apiKey", "")
                                            )
                                        }
                                        Toast.makeText(context, "Google removed", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                ) {
                                    Text("Remove", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Button(
                                enabled = !googleFetching && googleKey.isNotBlank(),
                                onClick = {
                                    val clean = googleKey.trim()
                                    scope.launch {
                                        googleFetching = true
                                        val fetched = if (googleModels.isNotEmpty()) {
                                            googleModels
                                        } else {
                                            RnaFreeAiRouter.fetchGoogleModels(clean).getOrDefault(emptyList())
                                        }
                                        googleFetching = false
                                        RnaFreeAiRouter.saveUserGeminiApiKey(context, clean, autoActivate = true)
                                        if (fetched.isNotEmpty()) {
                                            RnaFreeAiRouter.saveGoogleFetchedModels(context, fetched)
                                        }
                                        if (isMobileCompanion) {
                                            val payload = JSONObject()
                                                .put("provider", "google")
                                                .put("apiKey", clean)
                                                .put("models", serializeSpecIdsToJson(fetched))
                                            onSendConfigToTv?.invoke(payload)
                                        }
                                        Toast.makeText(
                                            context,
                                            if (isMobileCompanion) "Google sent to TV" else "Google saved",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AiPurple,
                                    contentColor = Color(0xFF0A0E17)
                                ),
                                modifier = Modifier.testTag("google_save_btn")
                            ) {
                                Text(if (isMobileCompanion) "Send to TV" else "Save", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    AddAiApiStep.SANDBASE -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AiDialogCard,
                            border = BorderStroke(1.dp, AiGreenRecommended.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("1. Open the SandBase website.", color = Color.White, fontSize = 13.sp)
                                Text("2. Create an API key and copy it.", color = Color.White, fontSize = 13.sp)
                                Text("3. Come back here and paste it below.", color = Color.White, fontSize = 13.sp)
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { openExternalUrl(RnaFreeAiRouter.SANDBASE_WEBSITE_URL) },
                                    border = BorderStroke(1.dp, AiGreenRecommended),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AiGreenRecommended),
                                    modifier = Modifier.testTag("sandbase_open_site_btn")
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open SandBase", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = sandBaseKey,
                            onValueChange = { sandBaseKey = it },
                            singleLine = true,
                            label = { Text("SandBase API Key", color = AiMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AiGreenRecommended,
                                unfocusedBorderColor = AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_ai_sandbase_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = !sandBaseFetching && sandBaseKey.isNotBlank(),
                                onClick = {
                                    scope.launch {
                                        sandBaseFetching = true
                                        sandBaseStatus = null
                                        val res = RnaFreeAiRouter.fetchSandBaseModels(sandBaseKey)
                                        sandBaseFetching = false
                                        res.onSuccess { list ->
                                            sandBaseModels = list
                                            sandBaseStatus = "Fetched ${list.size} models"
                                        }.onFailure { err ->
                                            sandBaseStatus = err.message ?: "Fetch failed"
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("sandbase_fetch_models_btn")
                            ) {
                                if (sandBaseFetching) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AiGreenRecommended)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Models")
                            }
                            sandBaseStatus?.let { msg ->
                                Text(msg, color = AiMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (RnaFreeAiRouter.getSandBaseApiKey(context).isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        sandBaseKey = ""
                                        RnaFreeAiRouter.saveSandBaseApiKey(context, "")
                                        if (isMobileCompanion) {
                                            onSendConfigToTv?.invoke(
                                                JSONObject().put("provider", "sandbase").put("apiKey", "")
                                            )
                                        }
                                        Toast.makeText(context, "SandBase removed", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                ) {
                                    Text("Remove", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Button(
                                enabled = !sandBaseFetching && sandBaseKey.isNotBlank(),
                                onClick = {
                                    val clean = sandBaseKey.trim()
                                    scope.launch {
                                        sandBaseFetching = true
                                        val fetched = if (sandBaseModels.isNotEmpty()) {
                                            sandBaseModels
                                        } else {
                                            RnaFreeAiRouter.fetchSandBaseModels(clean).getOrDefault(emptyList())
                                        }
                                        sandBaseFetching = false
                                        // saveSandBaseApiKey enforces: only alibaba/qwen3.7-flash enabled by default!
                                        RnaFreeAiRouter.saveSandBaseApiKey(context, clean, fetched)
                                        if (isMobileCompanion) {
                                            val payload = JSONObject()
                                                .put("provider", "sandbase")
                                                .put("apiKey", clean)
                                                .put("models", serializeSpecIdsToJson(fetched))
                                            onSendConfigToTv?.invoke(payload)
                                        }
                                        Toast.makeText(
                                            context,
                                            if (isMobileCompanion) "SandBase sent to TV" else "SandBase saved",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AiGreenRecommended,
                                    contentColor = Color(0xFF071A0E)
                                ),
                                modifier = Modifier.testTag("sandbase_save_btn")
                            ) {
                                Text(if (isMobileCompanion) "Send to TV" else "Save", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    AddAiApiStep.CUSTOM_OPENAI -> {
                        OutlinedTextField(
                            value = customUrl,
                            onValueChange = { customUrl = it },
                            singleLine = true,
                            label = { Text("Endpoint URL", color = AiMuted) },
                            placeholder = { Text("https://api.example.com/v1", color = AiMuted.copy(alpha = 0.6f)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AiAccentCyan,
                                unfocusedBorderColor = AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_openai_url_input")
                        )

                        OutlinedTextField(
                            value = customKey,
                            onValueChange = { customKey = it },
                            singleLine = true,
                            label = { Text("API Key (Optional)", color = AiMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AiAccentCyan,
                                unfocusedBorderColor = AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_openai_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = !customFetching && customUrl.isNotBlank(),
                                onClick = {
                                    scope.launch {
                                        customFetching = true
                                        customStatus = null
                                        val res = RnaFreeAiRouter.fetchCustomOpenAiModels(customUrl, customKey)
                                        customFetching = false
                                        res.onSuccess { ids ->
                                            customFetchedIds = ids
                                            customSelectedIds = ids.toSet()
                                            customStatus = "Fetched ${ids.size} models"
                                        }.onFailure { err ->
                                            customStatus = err.message ?: "Fetch failed"
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("custom_openai_fetch_btn")
                            ) {
                                if (customFetching) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AiAccentCyan)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Models")
                            }
                            customStatus?.let { msg ->
                                Text(msg, color = AiMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            }
                        }

                        if (customFetchedIds.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AiDialogCard,
                                border = BorderStroke(1.dp, AiDialogBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(8.dp)
                                ) {
                                    customFetchedIds.forEach { mid ->
                                        val checked = mid in customSelectedIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    customSelectedIds = if (checked) {
                                                        customSelectedIds - mid
                                                    } else {
                                                        customSelectedIds + mid
                                                    }
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { next ->
                                                    customSelectedIds = if (next) {
                                                        customSelectedIds + mid
                                                    } else {
                                                        customSelectedIds - mid
                                                    }
                                                },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = AiAccentCyan,
                                                    uncheckedColor = AiMuted
                                                )
                                            )
                                            Text(
                                                text = mid,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customManualModels,
                            onValueChange = { customManualModels = it },
                            singleLine = true,
                            label = { Text("Manual Model IDs (comma-separated)", color = AiMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AiAccentCyan,
                                unfocusedBorderColor = AiDialogBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_openai_manual_models_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (RnaFreeAiRouter.isCustomOpenAiConfigured(context)) {
                                TextButton(
                                    onClick = {
                                        RnaFreeAiRouter.saveCustomOpenAiConfig(context, "", "", emptyList())
                                        if (isMobileCompanion) {
                                            onSendConfigToTv?.invoke(
                                                JSONObject()
                                                    .put("provider", "custom_openai")
                                                    .put("endpointUrl", "")
                                                    .put("apiKey", "")
                                                    .put("models", JSONArray())
                                            )
                                        }
                                        Toast.makeText(context, "Custom endpoint removed", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                ) {
                                    Text("Remove", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }

                            Button(
                                enabled = customUrl.isNotBlank() &&
                                    (customSelectedIds.isNotEmpty() || customManualModels.isNotBlank()),
                                onClick = {
                                    val manual = customManualModels
                                        .split(",", "\n")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    val finalModels = (customSelectedIds.toList() + manual).distinct()
                                    val normalized = RnaFreeAiRouter.normalizeOpenAiBaseUrl(customUrl)
                                    val validScheme = normalized.startsWith("https://", true) ||
                                        normalized.startsWith("http://", true)
                                    if (!validScheme) {
                                        customStatus = "Enter a valid http/https URL"
                                        return@Button
                                    }
                                    if (finalModels.isEmpty()) {
                                        customStatus = "Add or fetch at least one model"
                                        return@Button
                                    }
                                    RnaFreeAiRouter.saveCustomOpenAiConfig(context, normalized, customKey, finalModels)
                                    if (isMobileCompanion) {
                                        val arr = JSONArray()
                                        finalModels.forEach { arr.put(it) }
                                        onSendConfigToTv?.invoke(
                                            JSONObject()
                                                .put("provider", "custom_openai")
                                                .put("endpointUrl", normalized)
                                                .put("apiKey", customKey.trim())
                                                .put("modelIds", arr)
                                        )
                                    }
                                    Toast.makeText(
                                        context,
                                        if (isMobileCompanion) "Custom endpoint sent to TV" else "Custom endpoint saved",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AiAccentCyan,
                                    contentColor = Color(0xFF0A0E17)
                                ),
                                modifier = Modifier.testTag("custom_openai_save_btn")
                            ) {
                                Text(if (isMobileCompanion) "Send to TV" else "Save", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun serializeSpecIdsToJson(models: List<FreeAiModelSpec>): JSONArray {
    val arr = JSONArray()
    models.forEach { s ->
        arr.put(
            JSONObject().apply {
                put("id", s.id)
                put("displayName", s.displayName)
                put("provider", s.provider)
                put("rateLimitBadge", s.rateLimitBadge)
                put("contextBadge", s.contextBadge)
                put("hasVision", s.hasVision)
                put("hasTools", s.hasTools)
                put("baseReliability", s.baseReliability)
                put("openAiModelId", s.openAiModelId)
            }
        )
    }
    return arr
}

@Composable
fun ManageAiProvidersDialog(
    context: Context,
    isMobileCompanion: Boolean = false,
    onActionToTv: ((JSONObject, (JSONObject?) -> Unit) -> Unit)? = null,
    onRefreshSnapshot: (((JSONObject?) -> Unit) -> Unit)? = null,
    onOpenAddAiApi: () -> Unit,
    onDismiss: () -> Unit
) {
    val configVersion by RnaFreeAiRouter.configVersion.collectAsState()
    var snapshot by remember { mutableStateOf(RnaFreeAiRouter.buildAiManagementSnapshotJson(context)) }
    var expandedProviderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingSandBaseWarningModelId by remember { mutableStateOf<String?>(null) }
    var showSingleModelPicker by remember { mutableStateOf(false) }

    LaunchedEffect(configVersion, isMobileCompanion) {
        if (isMobileCompanion && onRefreshSnapshot != null) {
            onRefreshSnapshot { remote ->
                if (remote != null && remote.has("providers")) {
                    snapshot = remote
                }
            }
        } else {
            snapshot = RnaFreeAiRouter.buildAiManagementSnapshotJson(context)
        }
    }

    fun dispatchAction(action: JSONObject) {
        if (isMobileCompanion && onActionToTv != null) {
            onActionToTv(action) { updated ->
                if (updated != null && updated.has("providers")) {
                    snapshot = updated
                }
            }
        } else {
            snapshot = RnaFreeAiRouter.applyAiManagementAction(context, action)
        }
    }

    val providersArr = snapshot.optJSONArray("providers") ?: JSONArray()
    val fallbackDisabled = snapshot.optBoolean("fallbackDisabled", false)
    val singleModelOverrideId = snapshot.optString("singleModelOverrideId", "")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = AiDialogBg,
            border = BorderStroke(1.5.dp, AiAccentCyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 660.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AiAccentCyan)
                        Text(
                            text = "Manage AI",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onOpenAddAiApi,
                            modifier = Modifier.testTag("manage_ai_add_api_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = AiGreenRecommended, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add AI API", color = AiGreenRecommended, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("manage_ai_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Disable fallback chain and use only
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (fallbackDisabled) AiAmber.copy(alpha = 0.16f) else AiDialogCard,
                    border = BorderStroke(1.dp, if (fallbackDisabled) AiAmber else AiDialogBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSingleModelPicker = !showSingleModelPicker }
                        .testTag("manage_ai_single_model_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (fallbackDisabled) AiAmber else AiAccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (fallbackDisabled) {
                                    "Using Only: ${singleModelOverrideId.substringAfter(":")}"
                                } else {
                                    "Disable fallback chain and use only"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (fallbackDisabled) {
                            TextButton(
                                onClick = {
                                    dispatchAction(
                                        JSONObject()
                                            .put("action", "set_single_model")
                                            .put("modelId", "")
                                    )
                                }
                            ) {
                                Text("Reset", color = AiAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showSingleModelPicker) {
                        item(key = "single_picker_header") {
                            Text(
                                text = "Choose a single model",
                                color = AiAccentCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        for (i in 0 until providersArr.length()) {
                            val prov = providersArr.optJSONObject(i) ?: continue
                            val models = prov.optJSONArray("models") ?: continue
                            for (j in 0 until models.length()) {
                                val m = models.optJSONObject(j) ?: continue
                                val mid = m.optString("id")
                                val mName = m.optString("displayName", mid)
                                val isSel = fallbackDisabled && singleModelOverrideId == mid
                                item(key = "pick_$mid") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSel) AiAccentCyan.copy(alpha = 0.22f) else AiDialogCard,
                                        border = BorderStroke(1.dp, if (isSel) AiAccentCyan else AiDialogBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                dispatchAction(
                                                    JSONObject()
                                                        .put("action", "set_single_model")
                                                        .put("modelId", mid)
                                                )
                                                showSingleModelPicker = false
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "$mName (${prov.optString("displayName")})",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSel) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = AiAccentCyan, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        for (i in 0 until providersArr.length()) {
                            val prov = providersArr.optJSONObject(i) ?: continue
                            val provId = prov.optString("id")
                            val provName = prov.optString("displayName", provId)
                            val provEnabled = prov.optBoolean("enabled", true)
                            val isByo = prov.optBoolean("isByo", false)
                            val isRecommended = prov.optBoolean("isRecommended", false)
                            val enabledCount = prov.optInt("enabledCount", 0)
                            val modelCount = prov.optInt("modelCount", 0)
                            val modelsArr = prov.optJSONArray("models") ?: JSONArray()
                            val isExpanded = provId in expandedProviderIds

                            item(key = "prov_$provId") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = AiDialogCard,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isRecommended) AiGreenRecommended.copy(alpha = 0.55f) else AiDialogBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(start = 8.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = provName,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 15.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (isRecommended) {
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = AiGreenRecommended
                                                        ) {
                                                            Text(
                                                                text = "Recommended",
                                                                color = Color(0xFF071A0E),
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontSize = 9.sp,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = "$enabledCount / $modelCount enabled",
                                                    color = AiMuted,
                                                    fontSize = 11.sp
                                                )
                                            }

                                            if (isByo) {
                                                IconButton(
                                                    onClick = {
                                                        dispatchAction(
                                                            JSONObject()
                                                                .put("action", "clear_provider")
                                                                .put("providerId", provId)
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("manage_ai_delete_$provId")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Remove $provName",
                                                        tint = Color(0xFFF87171),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }

                                            // Chevron expand arrow (NO horizontal line) placed BEFORE the toggle switch
                                            IconButton(
                                                onClick = {
                                                    expandedProviderIds = if (isExpanded) {
                                                        expandedProviderIds - provId
                                                    } else {
                                                        expandedProviderIds + provId
                                                    }
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("manage_ai_expand_$provId")
                                            ) {
                                                Icon(
                                                    imageVector = if (isExpanded) {
                                                        Icons.Default.KeyboardArrowDown
                                                    } else {
                                                        Icons.Default.ChevronRight
                                                    },
                                                    contentDescription = if (isExpanded) "Collapse $provName" else "Expand $provName",
                                                    tint = Color.White
                                                )
                                            }

                                            Switch(
                                                checked = provEnabled,
                                                onCheckedChange = { next ->
                                                    dispatchAction(
                                                        JSONObject()
                                                            .put("action", "toggle_provider")
                                                            .put("providerId", provId)
                                                            .put("enabled", next)
                                                    )
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.White,
                                                    checkedTrackColor = if (isRecommended) AiGreenRecommended else AiAccentCyan
                                                ),
                                                modifier = Modifier.testTag("manage_ai_toggle_$provId")
                                            )
                                        }

                                        AnimatedVisibility(visible = isExpanded) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                                            ) {
                                                HorizontalDivider(color = AiDialogBorder)
                                                Spacer(Modifier.height(6.dp))
                                                for (j in 0 until modelsArr.length()) {
                                                    val m = modelsArr.optJSONObject(j) ?: continue
                                                    val modelId = m.optString("id")
                                                    val modelName = m.optString("displayName", modelId)
                                                    val modelEnabled = m.optBoolean("enabled", true)
                                                    val needsWarning = m.optBoolean("requiresRateLimitWarning", false) ||
                                                        RnaFreeAiRouter.isSandBaseWarningRequired(modelId)
                                                    val isSbDefault = m.optBoolean("isSandBaseDefault", false)

                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = modelName,
                                                                    color = if (modelEnabled) Color.White else AiMuted,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 13.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                if (isSbDefault) {
                                                                    Surface(
                                                                        shape = RoundedCornerShape(999.dp),
                                                                        color = AiGreenRecommended.copy(alpha = 0.2f)
                                                                    ) {
                                                                        Text(
                                                                            text = "Default",
                                                                            color = AiGreenRecommended,
                                                                            fontWeight = FontWeight.Bold,
                                                                            fontSize = 9.sp,
                                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            Text(
                                                                text = m.optString("openAiModelId", modelId),
                                                                color = AiMuted,
                                                                fontSize = 10.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Switch(
                                                            checked = modelEnabled,
                                                            onCheckedChange = { next ->
                                                                if (next && needsWarning) {
                                                                    pendingSandBaseWarningModelId = modelId
                                                                } else {
                                                                    dispatchAction(
                                                                        JSONObject()
                                                                            .put("action", "toggle_model")
                                                                            .put("modelId", modelId)
                                                                            .put("enabled", next)
                                                                    )
                                                                }
                                                            },
                                                            colors = SwitchDefaults.colors(
                                                                checkedThumbColor = Color.White,
                                                                checkedTrackColor = if (isSbDefault) AiGreenRecommended else AiAccentCyan
                                                            ),
                                                            modifier = Modifier.testTag("manage_ai_model_toggle_$modelId")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingSandBaseWarningModelId?.let { warnId ->
        SandBaseRateLimitWarningDialog(
            onConfirm = {
                dispatchAction(
                    JSONObject()
                        .put("action", "toggle_model")
                        .put("modelId", warnId)
                        .put("enabled", true)
                )
                pendingSandBaseWarningModelId = null
            },
            onDismiss = { pendingSandBaseWarningModelId = null }
        )
    }
}
