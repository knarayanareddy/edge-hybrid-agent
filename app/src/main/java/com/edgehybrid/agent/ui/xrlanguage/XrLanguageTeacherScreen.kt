package com.edgehybrid.agent.ui.xrlanguage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.edgehybrid.agent.agent.LocalLiteRtEngine
import com.edgehybrid.agent.learning.xr.LessonLanguage
import com.edgehybrid.agent.learning.xr.LessonLanguages
import com.edgehybrid.agent.learning.xr.TeacherLanguages
import com.edgehybrid.agent.learning.xr.XrLessonPrompt
import kotlinx.coroutines.launch

/**
 * XR Language Teacher thin slice (Gallery parity): choose native/learn languages, attach a
 * still photo (Gallery grounds "this/that" in the live camera view), ask a question, and get a
 * short teaching reply from the loaded local multimodal model.
 *
 * Not ported: live camera preview, ASR/TTS speech loops, personas/voices, vocab games, and
 * sticker cutouts. Those need the tasks-audio/vision stack at full Gallery scale.
 */
@Composable
fun XrLanguageTeacherScreen(engine: LocalLiteRtEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var nativeLanguage by remember { mutableStateOf(LessonLanguages.byCode("en")) }
    var learnLanguage by remember { mutableStateOf(LessonLanguages.byCode("es")) }
    var goal by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var reply by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Load a vision model (e.g. Gemma 4 E2B) in Settings → Models, then pick a photo.") }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            photo = bitmap?.let { downscale(it, MAX_PHOTO_EDGE) }
            status = if (photo != null) "Photo attached." else "Could not decode that image."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("XR Language Teacher", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Photo-grounded language lessons from the local model. Pick what you want to " +
                "explain in, and what you want to learn.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("I speak (explain in)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        LanguageRow(
            selected = nativeLanguage,
            onSelect = { picked ->
                nativeLanguage = picked
                if (learnLanguage.code == picked.code) {
                    learnLanguage = LessonLanguages.all.first { it.code != picked.code }
                }
            },
        )

        Text("I want to learn", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        LanguageRow(
            selected = learnLanguage,
            onSelect = { picked ->
                learnLanguage = picked
                if (nativeLanguage.code == picked.code) {
                    nativeLanguage = LessonLanguages.all.first { it.code != picked.code }
                }
            },
        )

        OutlinedTextField(
            value = goal,
            onValueChange = { goal = it },
            label = { Text("Lesson goal (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        OutlinedButton(
            onClick = { picker.launch("image/*") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (photo == null) "Attach a photo" else "Replace photo") }

        photo?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Attached photo",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(XrLessonPrompt.starterQuestions) { starter ->
                FilterChip(
                    selected = question == starter,
                    onClick = { question = starter },
                    label = { Text(starter, fontSize = 11.sp) },
                )
            }
        }

        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text("Ask about the photo") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Button(
            onClick = {
                val bitmap = photo
                if (bitmap == null) {
                    status = "Attach a photo first — lessons are grounded in what you point at."
                    return@Button
                }
                val languages = runCatching { TeacherLanguages(nativeLanguage, learnLanguage) }
                    .getOrElse {
                        status = "Native and learn languages must differ."
                        return@Button
                    }
                scope.launch {
                    busy = true
                    status = "Asking the local model…"
                    runCatching {
                        engine.askWithImage(
                            systemPrompt = XrLessonPrompt.buildSystemPrompt(languages, goal),
                            text = XrLessonPrompt.buildUserPrompt(question, hasPhoto = true),
                            bitmap = bitmap,
                        )
                    }.onSuccess { answer ->
                        reply = answer.trim()
                        status = "Done (on-device)."
                    }.onFailure { error ->
                        status = "Failed: ${error.message}"
                    }
                    busy = false
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Ask") }

        Text(status, fontSize = 12.sp)

        if (reply.isNotBlank()) {
            Text("Teacher", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(reply, fontSize = 14.sp)
        }
    }
}

@Composable
private fun LanguageRow(selected: LessonLanguage, onSelect: (LessonLanguage) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(LessonLanguages.all) { language ->
            FilterChip(
                selected = selected.code == language.code,
                onClick = { onSelect(language) },
                label = { Text(language.nativeName, fontSize = 11.sp) },
            )
        }
    }
}

/** Downscales [bitmap] so its longest edge is at most [maxEdge]; recycles the source if scaled. */
private fun downscale(bitmap: Bitmap, maxEdge: Int): Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= maxEdge) return bitmap
    val scale = maxEdge.toFloat() / longest.toFloat()
    val scaled = Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

private const val MAX_PHOTO_EDGE = 512
