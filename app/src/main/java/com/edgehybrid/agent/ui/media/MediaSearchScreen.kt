package com.edgehybrid.agent.ui.media

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.edgehybrid.agent.media.CameraRollIndexer
import com.edgehybrid.agent.media.MediaMatch
import com.edgehybrid.agent.media.MediaRecord
import com.edgehybrid.agent.media.MediaSearchStore
import com.edgehybrid.agent.media.SmartAlbumIndexScheduler
import com.edgehybrid.agent.media.ThumbnailCache
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import androidx.work.WorkInfo
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun MediaSearchScreen(
    embedder: MediaPipeTextEmbedder,
    store: MediaSearchStore,
    indexer: CameraRollIndexer,
    thumbnails: ThumbnailCache,
    scheduler: SmartAlbumIndexScheduler,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress by indexer.progress.collectAsState()
    val workInfo by scheduler.observe().collectAsState(initial = null)
    val scheduled = workInfo?.state == WorkInfo.State.ENQUEUED || workInfo?.state == WorkInfo.State.RUNNING
    val indexing = scheduled || !progress.done
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Load EmbeddingGemma 2 (Settings → Models), then index your photos.") }
    var indexedCount by remember { mutableStateOf(0) }
    var results by remember { mutableStateOf<List<MediaMatch>>(emptyList()) }

    LaunchedEffect(Unit) { indexedCount = store.count() }

    // Keep the count and status in sync with the indexing run, including one that outlived this screen.
    LaunchedEffect(progress) {
        if (progress.message != CameraRollIndexer.IDLE.message) status = progress.message
        indexedCount = store.count()
    }
    LaunchedEffect(scheduled) {
        indexedCount = store.count()
        if (scheduled) status = "Indexing in the background…"
    }

    val startIndexing = {
        val path = embedder.loadedModelPath
        if (path == null) {
            status = "Load EmbeddingGemma 2 first (Settings → Models), then index."
        } else {
            scheduler.enqueue(path)
            status = "Indexing queued."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) startIndexing()
        else status = "Photo access denied. Grant it in system settings to index the camera roll."
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
            if (bitmap == null) {
                status = "Could not decode image."
                return@launch
            }
            val id = "pick:${UUID.randomUUID()}"
            val record = MediaRecord(id, uri.lastPathSegment ?: "photo", uri.toString(), System.currentTimeMillis())
            val vector = embedder.embedImage(bitmap)
            if (vector == null) {
                status = "Image embedding failed. Load EmbeddingGemma 2 first."
                return@launch
            }
            thumbnails.put(id, bitmap)
            store.index(record, vector)
            indexedCount = store.count()
            status = "Indexed a picked photo. $indexedCount total."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Instant Media Search", fontSize = 18.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text("On-device semantic photo search · EmbeddingGemma 2 · $indexedCount indexed",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (indexer.hasPermission()) {
                        startIndexing()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                            )
                        )
                    }
                },
                enabled = !indexing,
                modifier = Modifier.weight(1f),
            ) { Text(if (indexing) "Indexing…" else "Index camera roll") }

            OutlinedButton(
                onClick = { picker.launch("image/*") },
                enabled = !indexing,
                modifier = Modifier.weight(1f),
            ) { Text("Add photo") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val bitmap = demoBitmap()
                        val id = "demo:${UUID.randomUUID()}"
                        val vector = embedder.embedImage(bitmap)
                        if (vector == null) {
                            status = "Load EmbeddingGemma 2 first."
                        } else {
                            thumbnails.put(id, bitmap)
                            store.index(MediaRecord(id, "demo-red-black", "", System.currentTimeMillis()), vector)
                            indexedCount = store.count()
                            status = "Indexed a demo image. $indexedCount total."
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Add demo image") }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        store.clear()
                        thumbnails.clear()
                        results = emptyList()
                        indexedCount = 0
                        status = "Index cleared."
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Clear index") }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Describe the photo") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(onClick = {
            scope.launch {
                val vector = embedder.embed(query)
                if (vector == null) {
                    status = "Load EmbeddingGemma 2 first."
                } else {
                    results = store.search(vector)
                    status = if (results.isEmpty()) "No matches." else "${results.size} match(es)."
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Search") }

        Text(status, fontSize = 12.sp)

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.record.id }) { match ->
                Column {
                    ThumbnailFor(thumbnails, match)
                    Text("${match.record.label} · ${(match.score * 100).toInt()}%", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ThumbnailFor(thumbnails: ThumbnailCache, match: MediaMatch) {
    val bitmap by produceState<Bitmap?>(initialValue = null, match.record.id) {
        value = thumbnails.load(Uri.parse(match.record.uri), match.record.id)
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = match.record.label,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            contentScale = ContentScale.Crop,
        )
    }
}

private fun demoBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(180, 30, 30))
    val paint = Paint().apply { color = Color.rgb(20, 20, 20); style = Paint.Style.FILL }
    canvas.drawRect(60f, 80f, 260f, 180f, paint)
    return bitmap
}
