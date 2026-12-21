package com.dex.dw.assistant

/** Offline recognition spells numbers as words; turn runs of digit words into digits. */
object SpokenText {
    private val digits = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")

    fun normalize(text: String): String {
        if (!Regex("^(call|dial|text|sms|message) ").containsMatchIn(text)) return text
        val words = text.split(" ")
        val start = 1
        var end = start
        val number = StringBuilder()
        while (end < words.size) {
            val d = if (words[end] == "oh") 0 else digits.indexOf(words[end])
            if (d < 0) break
            number.append(d)
            end++
        }
        if (number.length < 3) return text
        return (listOf(words[0], number.toString()) + words.drop(end)).joinToString(" ")
    }
}
