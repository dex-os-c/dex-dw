package com.dex.dw.assistant

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A small on-device LLM that rewrites a free-form request into one safe offline command. */
object LocalModel {
    private val lock = Mutex()
    private var engine: LlmInference? = null

    private fun file(context: Context) = File(context.filesDir, "local.task")

    fun isInstalled(context: Context) = file(context).exists()

    /** Copies the picked model into app storage and proves that it loads. */
    suspend fun install(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                engine?.close()
                engine = null
                val part = File(context.filesDir, "local.part")
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    part.outputStream().use { input.copyTo(it) }
                }
                check(part.renameTo(file(context)))
                load(context)
                "Offline model is ready, boss."
            }.getOrElse {
                file(context).delete()
                File(context.filesDir, "local.part").delete()
                "That model did not load. Pick a .task file."
            }
        }
    }

    private fun load(context: Context): LlmInference = engine ?: LlmInference.createFromOptions(
        context,
        LlmInference.LlmInferenceOptions.builder()
            .setModelPath(file(context).path)
            .setMaxTokens(512)
            .build()
    ).also { engine = it }

    suspend fun command(context: Context, request: String): String? = withContext(Dispatchers.Default) {
        if (!isInstalled(context)) return@withContext null
        lock.withLock {
            runCatching {
                load(context).generateResponse(PROMPT + request + "\nCommand:")
                    .trim().lineSequence().first().trim().trim('"', '`')
            }.getOrNull()
        }
    }

    private const val PROMPT = """Turn the request into exactly one command from this list, or NONE.
open <app>
torch on|off
volume up|down
turn on|off hotspot|wifi|bluetooth
set timer <number> minutes
search <words>
youtube <words>
go home
Request: it is too dark in here
Command: torch on
Request: I want to watch cat videos
Command: youtube cat videos
Request: who are you
Command: NONE
Request: """
}
