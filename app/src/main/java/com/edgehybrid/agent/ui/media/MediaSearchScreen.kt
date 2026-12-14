package com.edgehybrid.agent.ui.media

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.edgehybrid.agent.media.IndexedMedia
import com.edgehybrid.agent.media.MediaSearchStore
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun MediaSearchScreen(
    embedder: MediaPipeTextEmbedder,
    store: MediaSearchStore,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Pick photos to index.") }
    var results by remember { mutableStateOf<List<Pair<IndexedMedia, Float>>>(emptyList()) }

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
            val vector = embedder.embedImage(bitmap)
            if (vector == null) {
                status = "Image embedding failed. Load EmbeddingGemma 2 first."
                return@launch
            }
            store.add(IndexedMedia(UUID.randomUUID().toString(), uri.lastPathSegment ?: "photo", bitmap, vector))
            status = "Indexed ${store.size()} photo(s)."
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
        Text("On-device semantic photo search · EmbeddingGemma 2", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch("image/*") }, modifier = Modifier.weight(1f)) {
                Text("Add photo")
            }
            Button(onClick = {
                scope.launch {
                    val bitmap = demoBitmap()
                    val vector = embedder.embedImage(bitmap)
                    if (vector != null) {
                        store.add(IndexedMedia(UUID.randomUUID().toString(), "demo-red-black", bitmap, vector))
                        status = "Indexed demo image. ${store.size()} photo(s)."
                    } else {
                        status = "Load EmbeddingGemma 2 first."
                    }
                }
            }, modifier = Modifier.weight(1f)) { Text("Add demo image") }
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
            items(results) { (media, score) ->
                Column {
                    media.bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = media.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    Text("${media.label} · ${(score * 100).toInt()}%", fontSize = 12.sp)
                }
            }
        }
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
