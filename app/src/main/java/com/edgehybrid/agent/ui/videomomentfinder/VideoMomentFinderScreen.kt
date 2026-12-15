package com.edgehybrid.agent.ui.videomomentfinder

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import com.edgehybrid.agent.videomomentfinder.MergedMomentInterval
import com.edgehybrid.agent.videomomentfinder.MomentScoring
import com.edgehybrid.agent.videomomentfinder.VideoFrameIndexer
import kotlinx.coroutines.launch

/**
 * Video Moment Finder thin slice (Gallery parity): pick a video, index its frames (one every
 * 2 s) into the shared EmbeddingGemma 2 vector store, then describe a moment in words to get
 * ranked, merged [MomentScoring] intervals. Gallery additionally interleaves window audio and
 * exports clips; this slice is frames-only with timestamps.
 */
@Composable
fun VideoMomentFinderScreen(
    embedder: MediaPipeTextEmbedder,
    indexer: VideoFrameIndexer,
) {
    val scope = rememberCoroutineScope()
    val progress by indexer.progress.collectAsState()

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var videoKey by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("a person talking to the camera") }
    var status by remember { mutableStateOf("Load EmbeddingGemma 2 (Settings → Models), then pick a video.") }
    var intervals by remember { mutableStateOf<List<MergedMomentInterval>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        pickedUri = uri
        videoKey = null
        intervals = emptyList()
        status = "Video selected. Tap Index frames."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Video Moment Finder", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Semantic search over one video's frames. Results are time ranges, best match " +
                "first. Frames only — no clip export in this slice.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
            onClick = { picker.launch("video/*") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (pickedUri == null) "Pick a video" else "Pick a different video") }

        Button(
            onClick = {
                val uri = pickedUri ?: return@Button
                scope.launch {
                    busy = true
                    status = "Indexing frames…"
                    videoKey = indexer.indexVideo(uri)
                    status = if (videoKey != null) {
                        progress.message
                    } else {
                        "Indexing failed — is EmbeddingGemma 2 loaded?"
                    }
                    busy = false
                }
            },
            enabled = !busy && pickedUri != null && embedder.loadedModelPath != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Index frames") }

        if (!progress.done) {
            Text(progress.message, fontSize = 12.sp)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Describe the moment") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Button(
            onClick = {
                val key = videoKey ?: run {
                    status = "Index a video first."
                    return@Button
                }
                scope.launch {
                    busy = true
                    val found = indexer.search(key, query, topK = 10)
                    intervals = found.orEmpty()
                    status = when {
                        found == null -> "Text embedding unavailable — load EmbeddingGemma 2 first."
                        found.isEmpty() -> "No moments matched. Try a different description."
                        else -> "Found ${found.size} moment(s)."
                    }
                    busy = false
                }
            },
            enabled = !busy && videoKey != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Find moments") }

        Text(status, fontSize = 12.sp)

        intervals.forEach { interval ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${MomentScoring.formatTime(interval.startTimeMs)} – " +
                        MomentScoring.formatTime(interval.endTimeMs),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Match ${(interval.bestScore * 100).toInt()}% · " +
                        "${interval.resultIds.size} window(s)",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
