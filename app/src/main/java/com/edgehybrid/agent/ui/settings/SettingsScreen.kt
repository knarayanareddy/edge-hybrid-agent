package com.edgehybrid.agent.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.BuildConfig
import com.edgehybrid.agent.data.local.LessonEntity
import com.edgehybrid.agent.data.local.LessonsDao
import com.edgehybrid.agent.data.local.SecureKeyStore
import com.edgehybrid.agent.flags.FeatureFlag
import com.edgehybrid.agent.flags.FeatureFlags
import com.edgehybrid.agent.flags.ForceRoute
import com.edgehybrid.agent.flags.SharedPreferencesFlagStore
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.foundation.layout.Arrangement

/** Taps on the version row that unlock the hidden developer-options card (roadmap 0.4). */
private const val DEV_MENU_TAPS = 7

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    keyStore: SecureKeyStore,
    lessonsDao: LessonsDao,
    onNavigateBack: () -> Unit,
    localInferenceEngine: com.edgehybrid.agent.agent.LocalLiteRtEngine? = null,
    deviceCapabilityProbe: com.edgehybrid.agent.agent.DeviceCapabilityProbe? = null,
    textEmbedder: com.edgehybrid.agent.rag.MediaPipeTextEmbedder? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val appContextForModes = LocalContext.current.applicationContext
    val modeStore = remember(appContextForModes) {
        com.edgehybrid.agent.flags.InferenceModeStore(
            com.edgehybrid.agent.flags.SharedPreferencesFlagStore(appContextForModes)
        )
    }
    var inferenceMode by remember { mutableStateOf(modeStore.mode) }

    var openRouterKey by remember { mutableStateOf(keyStore.getOpenRouterApiKey()) }
    var typeSafeKey by remember { mutableStateOf(keyStore.getTypeSafeApiKey()) }
    var geminiKey by remember { mutableStateOf(keyStore.getGeminiApiKey()) }
    var groqKey by remember { mutableStateOf(keyStore.getGroqApiKey()) }
    var telegramBotToken by remember { mutableStateOf(keyStore.getTelegramBotToken()) }
    var telegramChatId by remember { mutableStateOf(keyStore.getTelegramChatId()) }
    var selectedModel by remember { mutableStateOf(keyStore.getSelectedCloudModel()) }
    var jevEnabled by remember { mutableStateOf(keyStore.isJevRoutingEnabled()) }
    var localFallbackEnabled by remember { mutableStateOf(keyStore.isLocalFallbackEnabled()) }

    /** "openrouter" | "google_ai_studio" */
    var preferredProvider by remember { mutableStateOf(keyStore.getPreferredProvider()) }

    // ── Developer options (roadmap 0.4): tap the version row 7 times to unlock ──
    val appContext = LocalContext.current
    val featureFlags = remember(appContext) { FeatureFlags(SharedPreferencesFlagStore(appContext)) }
    var devMenuOpen by remember { mutableStateOf(false) }
    var devTapCount by remember { mutableIntStateOf(0) }
    var flagStates by remember { mutableStateOf(featureFlags.snapshot()) }
    var forceRoute by remember { mutableStateOf(featureFlags.forceRoute) }

    var lessons by remember { mutableStateOf<List<LessonEntity>>(emptyList()) }
    var savedSnackbar by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        lessons = lessonsDao.getActiveLessons(15)
    }

    Scaffold(
        snackbarHost = {
            if (savedSnackbar) {
                Snackbar(
                    modifier = Modifier.padding(16.dp),
                    action = {
                        TextButton(onClick = { savedSnackbar = false }) { Text("OK") }
                    }
                ) {
                    Text("Settings saved successfully!")
                }
            }
        }
    ) { padding ->
        if (showModels && localInferenceEngine != null && deviceCapabilityProbe != null) {
            ModelsScreen(
                probe = deviceCapabilityProbe,
                engine = localInferenceEngine,
                textEmbedder = textEmbedder,
                onNavigateBack = { showModels = false },
            )
        } else if (showLicenses) {
            OpenSourceLicensesScreen(onNavigateBack = { showLicenses = false })
        } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // ── Inference mode (cloud / on-device) ────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Inference mode",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Choose where chat runs. Takes effect on the next message.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                ) {
                    com.edgehybrid.agent.flags.InferenceMode.entries.forEachIndexed { i, option ->
                        val selected = inferenceMode == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    modeStore.mode = option
                                    inferenceMode = option
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (i < com.edgehybrid.agent.flags.InferenceMode.entries.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(48.dp)
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                }
                Text(
                    text = inferenceMode.description,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    text = "Cloud model: " + selectedModel.ifBlank { "not configured" } +
                        "  ·  On-device: " +
                        (localInferenceEngine?.loadedModelPath?.substringAfterLast('/') ?: "not loaded"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            // ── Provider Picker ────────────────────────────────────────────
            item {
                Text(
                    text = "Inference Provider",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Choose where your prompts are sent",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                ProviderSegmentedButtons(
                    selectedProvider = preferredProvider,
                    onProviderSelected = { preferredProvider = it }
                )
            }

            // ── Contextual model hint ──────────────────────────────────────
            item {
                if (preferredProvider == SecureKeyStore.PROVIDER_GOOGLE_AI_STUDIO) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Google AI Studio mode",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Calls generativelanguage.googleapis.com directly using your Gemini API key — no OpenRouter credits needed. " +
                                "Recommended model: gemini-3.5-flash",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "OpenRouter mode",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                "Routes to 300+ models via openrouter.ai. Free tier available via openrouter/free. " +
                                "Default model: openrouter/free",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ── Model ID ──────────────────────────────────────────────────
            item {
                OutlinedTextField(
                    value = selectedModel,
                    onValueChange = { selectedModel = it },
                    label = { Text("Model ID") },
                    placeholder = {
                        Text(
                            if (preferredProvider == SecureKeyStore.PROVIDER_GOOGLE_AI_STUDIO)
                                "e.g. gemini-3.5-flash"
                            else
                                "e.g. openrouter/free"
                        )
                    },
                    supportingText = {
                        Text(
                            if (preferredProvider == SecureKeyStore.PROVIDER_GOOGLE_AI_STUDIO)
                                "No provider prefix for Google AI Studio models"
                            else
                                "Use provider/model-name format for OpenRouter"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (preferredProvider == SecureKeyStore.PROVIDER_GOOGLE_AI_STUDIO) {
                        SuggestionChip(
                            onClick = { selectedModel = "gemini-3.5-flash" },
                            label = { Text("Gemini 3.5 Flash", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                        SuggestionChip(
                            onClick = { selectedModel = "gemini-3-flash-preview" },
                            label = { Text("Gemini 3 Preview", fontSize = 11.sp) }
                        )
                        SuggestionChip(
                            onClick = { selectedModel = "gemini-3.5-flash-lite" },
                            label = { Text("Gemini 3.5 Lite", fontSize = 11.sp) }
                        )
                    } else {
                        SuggestionChip(
                            onClick = { selectedModel = "openrouter/free" },
                            label = { Text("OpenRouter Free", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                        SuggestionChip(
                            onClick = { selectedModel = "nvidia/nemotron-3.5-lightning:free" },
                            label = { Text("Nemotron Free", fontSize = 11.sp) }
                        )
                        SuggestionChip(
                            onClick = { selectedModel = "google/gemini-3.8-flash" },
                            label = { Text("Gemini 3.8", fontSize = 11.sp) }
                        )
                    }
                }
            }

            // ── API Credentials ───────────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "API Credentials (Encrypted on Device)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SecretKeyField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = "Gemini API Key (Google AI Studio)",
                    placeholder = "AQ... or AIza...",
                    supportingText = "Get yours free at aistudio.google.com/apikey"
                )
            }

            item {
                SecretKeyField(
                    value = openRouterKey,
                    onValueChange = { openRouterKey = it },
                    label = "OpenRouter API Key",
                    placeholder = "sk-or-..."
                )
            }

            item {
                SecretKeyField(
                    value = typeSafeKey,
                    onValueChange = { typeSafeKey = it },
                    label = "TypeSafe JEV API Key"
                )
            }

            item {
                SecretKeyField(
                    value = groqKey,
                    onValueChange = { groqKey = it },
                    label = "Groq Whisper API Key (Free STT)",
                    placeholder = "gsk_...",
                    supportingText = "Used for Whisper Large meeting transcription (free at console.groq.com)"
                )
            }

            // ── External Integrations ──────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "External Integrations",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Telegram bot messaging and meeting notes dispatch",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                OutlinedTextField(
                    value = telegramBotToken,
                    onValueChange = { telegramBotToken = it },
                    label = { Text("Telegram Bot Token (Optional)") },
                    placeholder = { Text("123456789:ABCdefGhIJKlmNoPQRsTUVwxyZ") },
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = { Text("Create via @BotFather on Telegram to send direct bot messages") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = telegramChatId,
                    onValueChange = { telegramChatId = it },
                    label = { Text("Telegram Default Chat ID (Optional)") },
                    placeholder = { Text("e.g. 987654321 or @yourchannel") },
                    supportingText = { Text("Your user ID or channel where the agent should send summaries") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ── Routing Toggles ────────────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Inference & Routing",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("JEV System 1 Smart Routing", fontWeight = FontWeight.SemiBold)
                        Text(
                            "JEV risk checks always run in this build; this toggle takes " +
                                "effect with the hybrid router (roadmap P2)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Reserved: nothing reads this preference yet (see docs/ROADMAP_REVIEW.md).
                    Switch(
                        checked = jevEnabled,
                        onCheckedChange = { jevEnabled = it },
                        enabled = false
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local LiteRT Engine Fallback", fontWeight = FontWeight.SemiBold)
                        Text(
                            "No local engine is bound yet — ships with LiteRT-LM (roadmap P1)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Reserved: no LocalLiteRtEngine exists to consume this yet
                    // (di/PhaseFiveModule.kt). The flag it will read lives in the dev menu.
                    Switch(
                        checked = localFallbackEnabled,
                        onCheckedChange = { localFallbackEnabled = it },
                        enabled = false
                    )
                }
            }

            // ── Local models (P1) ─────────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Local models",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { showModels = true },
                    enabled = localInferenceEngine != null && deviceCapabilityProbe != null,
                ) { Text("Manage models and device capability") }
            }

            item {
                 HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                 Text(
                     text = "Gallery Features & Models",
                     fontSize = 16.sp,
                     fontWeight = FontWeight.Bold,
                     color = MaterialTheme.colorScheme.primary,
                 )
                 TextButton(
                     onClick = { showModels = true },
                     enabled = localInferenceEngine != null && deviceCapabilityProbe != null,
                 ) { Text("Open Features & Models screen") }
             }

            // ── Legal ──────────────────────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Open-source licenses",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = { showLicenses = true }) {
                    Text("View licenses and model terms")
                }
            }

            // ── Save ───────────────────────────────────────────────────────
            item {
                Button(
                    onClick = {
                        keyStore.setOpenRouterApiKey(openRouterKey)
                        keyStore.setTypeSafeApiKey(typeSafeKey)
                        keyStore.setGeminiApiKey(geminiKey)
                        keyStore.setGroqApiKey(groqKey)
                        keyStore.setTelegramBotToken(telegramBotToken)
                        keyStore.setTelegramChatId(telegramChatId)
                        keyStore.setSelectedCloudModel(selectedModel)
                        keyStore.setJevRoutingEnabled(jevEnabled)
                        keyStore.setLocalFallbackEnabled(localFallbackEnabled)
                        keyStore.setPreferredProvider(preferredProvider)
                        savedSnackbar = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Configuration")
                }
            }

            // ── Lessons Ledger ─────────────────────────────────────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Self-Correcting Lessons Ledger (${lessons.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Rules auto-learned by the agent to prevent repeating errors",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (lessons.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "No corrections learned yet",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                text = "When a tool call fails, you decline an action, or the " +
                                    "provider rejects a request, the agent writes a rule here and " +
                                    "carries it into every later prompt. Transient failures such as " +
                                    "timeouts and rate limits are ignored so a bad network moment " +
                                    "cannot permanently change its behaviour.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(lessons) { lesson ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Rule: ${lesson.rule}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Category: ${lesson.category} • Occurrences: ${lesson.frequency}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // ── About / hidden developer options (roadmap 0.4) ───────────────
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            devTapCount += 1
                            if (devTapCount >= DEV_MENU_TAPS) {
                                devMenuOpen = !devMenuOpen
                                devTapCount = 0
                            }
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = "Edge Hybrid Agent v${BuildConfig.VERSION_NAME} " +
                            "(${BuildConfig.VERSION_CODE})",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (devMenuOpen) {
                            "Developer options open"
                        } else {
                            "Tap the version repeatedly for developer options"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (devMenuOpen) {
                item {
                    DevMenuCard(
                        flagStates = flagStates,
                        onFlagChange = { flag, enabled ->
                            featureFlags.setEnabled(flag, enabled)
                            flagStates = featureFlags.snapshot()
                        },
                        forceRoute = forceRoute,
                        onForceRouteChange = { route ->
                            featureFlags.forceRoute = route
                            forceRoute = route
                        },
                        diagnostics = buildString {
                            appendLine(
                                "Edge Hybrid Agent ${BuildConfig.VERSION_NAME} " +
                                    "(${BuildConfig.VERSION_CODE})"
                            )
                            appendLine(
                                "device=${Build.MODEL} soc=${Build.SOC_MODEL} " +
                                    "sdk=${Build.VERSION.SDK_INT}"
                            )
                            appendLine(
                                "provider=${keyStore.getPreferredProvider()} " +
                                    "model=${keyStore.getSelectedCloudModel()}"
                            )
                            append(featureFlags.flagSummary())
                        }
                    )
                }
            }
        }
        }
    }
}

// ── Developer options card ───────────────────────────────────────────────────

/**
 * Phase rails from the superapp roadmap (`docs/ROADMAP_REVIEW.md`). Every flag defaults
 * OFF; a flag without a consumer yet is intentional — it is the rail its phase flips on
 * when the implementation lands, and this card makes that state visible instead of
 * hiding it behind a control that pretends to work.
 */
@Composable
private fun DevMenuCard(
    flagStates: Map<FeatureFlag, Boolean>,
    onFlagChange: (FeatureFlag, Boolean) -> Unit,
    forceRoute: ForceRoute,
    onForceRouteChange: (ForceRoute) -> Unit,
    diagnostics: String,
) {
    val clipboard = LocalClipboardManager.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Developer options",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Feature flags for the roadmap phases (all default OFF). A flag " +
                    "listed without a live consumer is reserved for the phase that ships it.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FeatureFlag.entries.forEach { flag ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${flag.label}  ·  ${flag.phase}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = flag.description,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = flagStates[flag] ?: false,
                        onCheckedChange = { onFlagChange(flag, it) }
                    )
                }
            }

            HorizontalDivider()

            Text(
                text = "Route override (inert until the hybrid router ships, P2)",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            ) {
                ForceRoute.entries.forEach { route ->
                    val selected = forceRoute == route
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { onForceRouteChange(route) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = route.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Text(
                text = "Takes effect when the local engine and router ship (P1–P2).",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = { clipboard.setText(AnnotatedString(diagnostics)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copy diagnostics")
            }
        }
    }
}

// ── Provider picker ──────────────────────────────────────────────────────────

@Composable
private fun ProviderSegmentedButtons(
    selectedProvider: String,
    onProviderSelected: (String) -> Unit
) {
    val options = listOf(
        SecureKeyStore.PROVIDER_OPENROUTER to "OpenRouter",
        SecureKeyStore.PROVIDER_GOOGLE_AI_STUDIO to "Google AI Studio"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
    ) {
        options.forEachIndexed { index, (key, label) ->
            val isSelected = selectedProvider == key
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    )
                    .clickable { onProviderSelected(key) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface
                )
            }
            // Divider between items
            if (index < options.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
        }
    }
}

@Composable
private fun SecretKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    supportingText: String? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supportingText?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide $label" else "Show $label"
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}
