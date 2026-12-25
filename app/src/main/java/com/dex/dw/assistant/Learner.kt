package com.dex.dw.assistant

/** Remembers how the AI solved a request, and reuses it for the same words or a new search term. */
object Learner {
    private val filler = Regex("\\b(hey|dex|bro|please|pls|can you|could you|for me|now)\\b")
    private val searchLike = Regex("^(youtube|search|navigate to) (.+)$")

    fun normalize(text: String) =
        text.lowercase().replace(filler, " ").replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex(" +"), " ")

    /** Returns the key and commands to store. A search term found in the request becomes a slot. */
    fun learn(request: String, commands: List<String>): Pair<String, String> {
        var key = normalize(request)
        val term = commands.firstNotNullOfOrNull { searchLike.find(it)?.groupValues?.get(2) }
        val slot = term?.let(::normalize)
        if (slot.isNullOrEmpty() || slot !in key) return key to commands.joinToString("\n")
        key = key.replaceFirst(slot, "{}")
        return key to commands.joinToString("\n") { c ->
            searchLike.find(c)?.takeIf { it.groupValues[2] == term }?.let { "${it.groupValues[1]} {}" } ?: c
        }
    }

    fun recall(saved: Map<String, String>, request: String): Pair<String, List<String>>? {
        val text = normalize(request)
        saved[text]?.let { return text to it.split("\n") }
        for ((key, value) in saved) {
            if ("{}" !in key || key.replace("{}", "").isBlank()) continue
            val pattern = key.split("{}").joinToString("(.+)") { Regex.escape(it) }
            val term = Regex(pattern).matchEntire(text)?.groupValues?.get(1) ?: continue
            return key to value.split("\n").map { it.replace("{}", term) }
        }
        return null
    }
}
