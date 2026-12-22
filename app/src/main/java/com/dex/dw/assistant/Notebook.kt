package com.dex.dw.assistant

import android.content.Context

/** Notes and facts the user asked Dex to keep. Stored on the phone, listed and deleted on request. */
class Notebook(context: Context) {
    private val prefs = context.getSharedPreferences("dex_notebook", Context.MODE_PRIVATE)

    private fun read(kind: String) = prefs.getString(kind, "").orEmpty().lines().filter { it.isNotBlank() }

    private fun add(kind: String, item: String) =
        prefs.edit().putString(kind, (read(kind) + item.replace('\n', ' ')).takeLast(50).joinToString("\n")).apply()

    fun facts() = read("facts")

    /** Null if this is not a notebook command. */
    fun handle(text: String): String? {
        val t = text.trim()
        Regex("(?:take a )?note(?: that)?:? (.+)", RegexOption.IGNORE_CASE).matchEntire(t)?.let {
            add("notes", it.groupValues[1])
            return "Noted, boss."
        }
        Regex("remember(?: that)? (.+)", RegexOption.IGNORE_CASE).matchEntire(t)?.let {
            add("facts", it.groupValues[1])
            return "I will remember that."
        }
        return when (t.lowercase()) {
            "show notes", "read my notes" -> read("notes").joinToString("\n").ifEmpty { "No notes yet." }
            "delete notes" -> {
                prefs.edit().remove("notes").apply()
                "Notes deleted."
            }
            else -> null
        }
    }

    fun clearFacts() = prefs.edit().remove("facts").apply()
}
