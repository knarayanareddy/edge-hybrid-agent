package com.edgehybrid.agent.ui.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.data.local.ChatSessionEntity

private data class PromptSuggestion(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)

@Composable
fun ChatsLandingView(
    sessions: List<ChatSessionEntity>,
    onSelectSession: (String) -> Unit,
    onStartNewChat: () -> Unit,
    onLaunchCamera: () -> Unit,
    onSendPrompt: (String) -> Unit = {},
    inferenceMode: com.edgehybrid.agent.flags.InferenceMode =
        com.edgehybrid.agent.flags.InferenceMode.CLOUD,
    cloudModel: String = "",
    localModel: String? = null,
    onModeChange: (com.edgehybrid.agent.flags.InferenceMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        PromptSuggestion(
            icon = Icons.Outlined.Search,
            title = "Search the web",
            subtitle = "Latest tech & world headlines",
            onClick = { onSendPrompt("Search the web for the latest major tech and world headlines today.") }
        ),
        PromptSuggestion(
            icon = Icons.Outlined.Inbox,
            title = "Info Box digest",
            subtitle = "Summarize saved links & notes",
            onClick = { onSendPrompt("Summarize my recently added Info Box bookmarks and reading notes into a concise overview.") }
        ),
        PromptSuggestion(
            icon = Icons.Outlined.Speed,
            title = "Device diagnostics",
            subtitle = "Battery, storage, and network",
            onClick = { onSendPrompt("Run a diagnostic check on my device status: battery percentage, storage, and Wi-Fi.") }
        ),
        PromptSuggestion(
            icon = Icons.Outlined.PhotoCamera,
            title = "Analyze a photo",
            subtitle = "Open camera or vision",
            onClick = onLaunchCamera
        ),
        PromptSuggestion(
            icon = Icons.Outlined.Schedule,
            title = "Scheduled tasks",
            subtitle = "Review active automations",
            onClick = { onSendPrompt("Show me my active scheduled tasks and automation routines.") }
        ),
        PromptSuggestion(
            icon = Icons.Outlined.Lightbulb,
            title = "Plan a project",
            subtitle = "Step-by-step architecture",
            onClick = { onSendPrompt("Let's plan out a project architecture step-by-step. What details should we start with?") }
        )
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Centered ChatGPT-style hero
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "What can I help with?",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(8.dp))

                InferenceModeSwitch(
                    mode = inferenceMode,
                    cloudModel = cloudModel,
                    localModel = localModel,
                    onModeChange = onModeChange,
                )
            }
        }

        // Horizontal ChatGPT-style prompt starter cards
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(suggestions) { item ->
                    Surface(
                        onClick = item.onClick,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(width = 168.dp, height = 96.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean recent conversations list (shown only when history exists)
        if (sessions.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = "Recent",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            val recent = sessions.take(5)
                            recent.forEachIndexed { index, session ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectSession(session.id) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = session.title.ifBlank { "Untitled conversation" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (index < recent.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp)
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

/**
 * Prominent, real inference-mode switch. Replaces the old hardcoded "OpenRouter Free"
 * badge. Shows the provider/model currently in effect so switching is unambiguous.
 */
@Composable
private fun InferenceModeSwitch(
    mode: com.edgehybrid.agent.flags.InferenceMode,
    cloudModel: String,
    localModel: String?,
    onModeChange: (com.edgehybrid.agent.flags.InferenceMode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(100.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            com.edgehybrid.agent.flags.InferenceMode.entries.forEach { option ->
                val selected = mode == option
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .clickable { onModeChange(option) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val active = when (mode) {
            com.edgehybrid.agent.flags.InferenceMode.CLOUD ->
                "Cloud · ${cloudModel.ifBlank { "not configured" }}"
            com.edgehybrid.agent.flags.InferenceMode.ON_DEVICE ->
                "On-device · ${localModel ?: "no model loaded"}"
            com.edgehybrid.agent.flags.InferenceMode.AUTO ->
                "Auto · ${if (localModel != null) localModel else cloudModel.ifBlank { "cloud" }}"
        }
        Text(
            text = active,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
