package com.edgehybrid.agent.agent

import android.content.Context
import java.io.File

data class LocalModelOption(
    val label: String,
    val path: String,
    val sizeMb: Long,
    val present: Boolean,
)

/**
 * Models a user can pick without typing a path.
 *
 * `/data/local/tmp` is shell-owned and can only be probed by exact path from the app
 * process, so the known files are listed explicitly; the app's own files dir is scanned
 * normally. Presence is rechecked on every discover/refresh.
 */
object LocalModelCatalog {
    private data class Candidate(val name: String, val path: String, val label: String, val sizeMb: Long)

    private val known = listOf(
        Candidate("gemma4-e2b.litertlm", "/data/local/tmp/gemma4-e2b.litertlm", "Gemma 4 E2B", 2_470),
        Candidate("gemma3-1b-sm8550.litertlm", "/data/local/tmp/gemma3-1b-sm8550.litertlm", "Gemma 3 1B · SM8550", 658),
        Candidate("qwen3-std.litertlm", "/data/local/tmp/qwen3-std.litertlm", "Qwen3 0.6B (test model)", 585),
        Candidate("qwen3-0.6b.litertlm", "/data/local/tmp/qwen3-0.6b.litertlm", "Qwen3 0.6B dynamic (GPU-only)", 328),
        Candidate("mobile_actions_q8_ekv1024.litertlm", "/data/local/tmp/mobile_actions_q8_ekv1024.litertlm", "FunctionGemma 270M", 276),
        // Gallery-parity on-device neural TTS models (MediaPipe TextToSpeech).
        Candidate("kokoro_int8_gpu_fp16.litertlm", "/data/local/tmp/kokoro_int8_gpu_fp16.litertlm", "Kokoro 82M TTS", 90),
        Candidate("pocket_tts_int8.litertlm", "/data/local/tmp/pocket_tts_int8.litertlm", "PocketTTS 100M", 110),
        Candidate("phonon_int8.litertlm", "/data/local/tmp/phonon_int8.litertlm", "Phonon 31M TTS", 35),
    )

    fun discover(context: Context): List<LocalModelOption> {
        val candidates = known.toMutableList()

        context.getExternalFilesDir(null)?.let { dir ->
            runCatching {
                dir.listFiles { file -> file.isFile && file.name.endsWith(".litertlm") }
                    ?.forEach { file ->
                        if (candidates.none { it.name == file.name }) {
                            candidates += Candidate(
                                name = file.name,
                                path = file.absolutePath,
                                label = file.name.removeSuffix(".litertlm"),
                                sizeMb = file.length() / (1024 * 1024),
                            )
                        }
                    }
            }
        }

        return candidates.map {
            LocalModelOption(
                label = it.label,
                path = it.path,
                sizeMb = it.sizeMb,
                present = File(it.path).exists(),
            )
        }.sortedWith(
            compareByDescending<LocalModelOption> { it.present }
                .thenByDescending { it.sizeMb }
        )
    }
}
