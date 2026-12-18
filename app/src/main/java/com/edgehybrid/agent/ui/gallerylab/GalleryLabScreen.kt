package com.edgehybrid.agent.ui.gallerylab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.agent.LocalLiteRtEngine
import com.edgehybrid.agent.audioscribe.AudioScribeTranscriber
import com.edgehybrid.agent.decisionlab.MediaPipeDecisionRunner
import com.edgehybrid.agent.flags.FeatureFlag
import com.edgehybrid.agent.flags.FeatureFlags
import com.edgehybrid.agent.flags.SharedPreferencesFlagStore
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import com.edgehybrid.agent.ui.audioscribe.AudioScribeScreen
import com.edgehybrid.agent.ui.decisionlab.DecisionLabScreen
import com.edgehybrid.agent.ui.tts.TtsScreen
import com.edgehybrid.agent.ui.videomomentfinder.VideoMomentFinderScreen
import com.edgehybrid.agent.ui.xrlanguage.XrLanguageTeacherScreen
import com.edgehybrid.agent.videomomentfinder.VideoFrameIndexer

private enum class GalleryLabDestination { HUB, DECISION_LAB, AUDIO_SCRIBE, LOCAL_TTS, VIDEO_MOMENT_FINDER, XR_LANGUAGE_TEACHER }

/**
 * Gallery Lab hub: the four Gallery-parity thin slices behind their feature flags
 * (Settings → developer options). Flag-off entries explain how to enable instead of opening.
 */
@Composable
fun GalleryLabScreen(
    decisionRunner: MediaPipeDecisionRunner,
    audioTranscriber: AudioScribeTranscriber,
    videoIndexer: VideoFrameIndexer,
    embedder: MediaPipeTextEmbedder,
    localEngine: LocalLiteRtEngine,
    selectedModelPath: String? = null,
    ttsEngine: com.edgehybrid.agent.tts.LocalTtsEngine,
    selectedTtsModelPath: String? = null,
) {
    val appContext = LocalContext.current.applicationContext
    val flags = remember(appContext) { FeatureFlags(SharedPreferencesFlagStore(appContext)) }
    var destination by remember { mutableStateOf(GalleryLabDestination.HUB) }

    when (destination) {
        GalleryLabDestination.HUB -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Gallery Lab", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Google AI Edge Gallery features, ported as flag-gated thin slices the " +
                        "same way as Instant Media Search. Enable each in Settings → developer " +
                        "options.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                LabEntryCard(
                    title = "Decision Lab",
                    subtitle = "Calibrated yes/no, choice and score answers (EmbeddingGemma 2).",
                    enabled = flags.isEnabled(FeatureFlag.DECISION_LAB),
                    onClick = { destination = GalleryLabDestination.DECISION_LAB },
                )
                LabEntryCard(
                    title = "Audio Scribe",
                    subtitle = "On-device Parakeet transcription (MediaPipe AudioTranscriber).",
                    enabled = flags.isEnabled(FeatureFlag.AUDIO_SCRIBE),
                    onClick = { destination = GalleryLabDestination.AUDIO_SCRIBE },
                )
                LabEntryCard(
                    title = "Local TTS",
                    subtitle = "On-device neural speech (MediaPipe: Kokoro / PocketTTS / Phonon).",
                    enabled = flags.isEnabled(FeatureFlag.LOCAL_TTS),
                    onClick = { destination = GalleryLabDestination.LOCAL_TTS },
                )
                LabEntryCard(
                    title = "Video Moment Finder",
                    subtitle = "Find moments in a video by describing them (frames + EmbeddingGemma 2).",
                    enabled = flags.isEnabled(FeatureFlag.VIDEO_MOMENT_FINDER),
                    onClick = { destination = GalleryLabDestination.VIDEO_MOMENT_FINDER },
                )
                LabEntryCard(
                    title = "XR Language Teacher",
                    subtitle = "Photo-grounded language lessons from the local vision model.",
                    enabled = flags.isEnabled(FeatureFlag.XR_LANGUAGE_TEACHER),
                    onClick = { destination = GalleryLabDestination.XR_LANGUAGE_TEACHER },
                )
            }
        }

        GalleryLabDestination.DECISION_LAB -> DecisionLabScreen(runner = decisionRunner)
        GalleryLabDestination.AUDIO_SCRIBE -> AudioScribeScreen(
            transcriber = audioTranscriber,
            selectedModelPath = selectedModelPath,
        )
        GalleryLabDestination.LOCAL_TTS -> TtsScreen(
            engine = ttsEngine,
            selectedModelPath = selectedTtsModelPath,
        )
        GalleryLabDestination.VIDEO_MOMENT_FINDER -> VideoMomentFinderScreen(
            embedder = embedder,
            indexer = videoIndexer,
        )
        GalleryLabDestination.XR_LANGUAGE_TEACHER -> XrLanguageTeacherScreen(engine = localEngine)
    }
}

@Composable
private fun LabEntryCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.6f else 0.35f),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!enabled) {
                Text(
                    "Off — enable it in Settings → developer options.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
