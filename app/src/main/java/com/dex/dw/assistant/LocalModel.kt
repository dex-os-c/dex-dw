package com.dex.dw.assistant

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A small on-device LLM that rewrites a free-form request into one safe offline command. */
object LocalModel {
    private val lock = Mutex()
    private var engine: LlmInference? = null

    private fun file(context: Context) = File(context.filesDir, "local.task")

    private const val BUNDLED = "model.task"

    /** True when a model was loaded by hand or ships inside the APK. */
    fun isAvailable(context: Context) =
        file(context).exists() || context.assets.list("llm")?.contains(BUNDLED) == true

    private fun unpack(context: Context) {
        if (file(context).exists()) return
        val part = File(context.filesDir, "local.part")
        context.assets.open("llm/$BUNDLED").use { input -> part.outputStream().use { input.copyTo(it) } }
        check(part.renameTo(file(context)))
    }

    /** Runs a real generation, so "ready" is proven. */
    suspend fun test(context: Context): String {
        val start = System.currentTimeMillis()
        val reply = chat(context, "Say hello to your boss.") ?: return "Offline model is NOT working."
        return "Offline model answered in ${(System.currentTimeMillis() - start) / 1000} s: $reply"
    }

    suspend fun chat(context: Context, question: String, history: List<String> = emptyList()): String? =
        generate(context, PERSONA.removeSuffix("User: ") + history.joinToString("") {
            it.take(200).replaceFirst("user:", "User:").replace(" | dex:", "\nMr. Dex:") + "\n"
        } + "User: " + question + "\nMr. Dex:")
            ?.substringBefore("User:")?.trim()?.ifBlank { null }

    private val scope = CoroutineScope(Dispatchers.Default)
    private var release: Job? = null

    /** Frees the model's RAM after two idle minutes. */
    private fun releaseLater() {
        release?.cancel()
        release = scope.launch {
            delay(120_000)
            lock.withLock {
                engine?.close()
                engine = null
            }
        }
    }

    private suspend fun generate(context: Context, prompt: String): String? = withContext(Dispatchers.Default) {
        if (!isAvailable(context)) return@withContext null
        lock.withLock {
            runCatching {
                unpack(context)
                load(context).generateResponse(prompt)
            }.getOrNull().also { releaseLater() }
        }
    }

    private const val PERSONA = """You are Mr. Dex, a witty, loyal phone butler like Jarvis. Call the user boss.
Answer in one or two short sentences. If you do not know, say so.
User: who are you
Mr. Dex: Mr. Dex, at your service, boss.
User: """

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

    suspend fun command(context: Context, request: String): String? =
        generate(context, PROMPT + request + "\nCommand:")
            ?.trim()?.lineSequence()?.first()?.trim()?.trim('"', '`')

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
