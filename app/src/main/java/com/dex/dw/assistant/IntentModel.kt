package com.dex.dw.assistant

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.sqrt

/** On-device intent model trained by tools/train_intent.py. Turns loose phrasing into a command. */
class IntentModel(stream: InputStream) {
    private val dim: Int
    private val labels: List<String>
    private val weights: Array<FloatArray>
    private val bias: FloatArray

    init {
        DataInputStream(stream.buffered()).use { data ->
            dim = data.readInt()
            labels = String(ByteArray(data.readInt()).also(data::readFully)).split(",")
            weights = Array(labels.size) { FloatArray(dim) { data.readFloat() } }
            bias = FloatArray(labels.size) { data.readFloat() }
        }
    }

    /** Null means "not sure" or "too complex": let Gemini handle it. */
    fun command(input: String): String? {
        val text = input.lowercase().trim().trimEnd('.', '!', '?')
        if (Regex("\\b(don't|dont|not|never|then|and)\\b").containsMatchIn(text.substringBefore(" saying "))) return null
        val (label, confidence) = classify(text)
        return if (confidence < 0.7f) null else build(label, text)
    }

    private fun classify(text: String): Pair<String, Float> {
        val words = text.split(Regex("\\s+"))
        val grams = words.map { "w:$it" } +
            (listOf("^") + words).zip(words + "$").map { (a, b) -> "b:$a $b" } +
            words.flatMap { w -> "<$w>".windowed(3).map { "c:$it" } }
        val x = HashMap<Int, Float>()
        for (g in grams) {
            var h = 0x811c9dc5.toInt()
            for (byte in g.toByteArray()) h = (h xor (byte.toInt() and 255)) * 16777619
            val i = (h.toLong() and 0xFFFFFFFFL).rem(dim).toInt()
            x[i] = (x[i] ?: 0f) + 1f
        }
        val norm = sqrt(x.values.sumOf { (it * it).toDouble() }).toFloat()
        val scores = labels.indices.map { c ->
            bias[c] + x.entries.sumOf { (weights[c][it.key] * it.value / norm).toDouble() }.toFloat()
        }
        val best = scores.indices.maxBy { scores[it] }
        return labels[best] to 1f / scores.sumOf { exp((it - scores[best]).toDouble()) }.toFloat()
    }

    private fun build(label: String, raw: String): String? {
        val text = raw.replace(Regex("^((dex|hey|bro|please|can you|i want you to|i want to) )+"), "")
        val short = text.replace(Regex("( (please|now|bro|for me))+$"), "")
        fun after(pattern: String) = Regex(pattern).find(short)?.groupValues?.get(1)?.trim()?.ifBlank { null }
        val device = Regex("wifi|wi-fi|bluetooth|hotspot").find(short)?.value
        return when (label) {
            "open" -> after("(?:open|launch|start|go to|show me) (?:the )?(.+?)(?: app)?$")?.let { "open $it" }
            "call" -> after("(?:call|ring|phone|dial|give) (?:to |my )?(.+?)(?: a call)?$")?.let { "call $it" }
            "message" -> {
                val m = Regex("(?:message|text|whatsapp|tell|send (?:a )?(?:message|sms) to|send) (.+?)(?: a message)?(?: on whatsapp)? (?:saying|that) (.+)")
                    .find(text) ?: return null
                if ("whatsapp" in text.substringBefore(" saying ")) return null // needs the agent
                val verb = "text"
                "$verb ${m.groupValues[1].removePrefix("my ")} saying ${m.groupValues[2]}"
            }
            "torch_on" -> "torch on"
            "torch_off" -> "torch off"
            "vol_up" -> "volume up"
            "vol_down" -> "volume down"
            "switch_on" -> device?.let { "turn on $it" }
            "switch_off" -> device?.let { "turn off $it" }
            "timer" -> Regex("\\d{1,3}").find(short)?.let { "set timer ${it.value} minutes" }
            "youtube" -> after("(?:play|search youtube for|youtube|show|find) (.+?)(?: videos)?(?: on youtube)?$")?.let { "youtube $it" }
            "search" -> after("(?:search google for|search for|search|google|look up) (.+)")?.let { "search $it" }
            "navigate" -> after("(?:navigate to|directions to|take me to|route to) (.+)")?.let { "navigate to $it" }
            "home" -> "go home"
            "back" -> "go back"
            "down" -> "scroll down"
            "up" -> "scroll up"
            "notifications" -> "read notifications"
            else -> null
        }
    }
}
