package com.dex.dw.assistant

sealed interface Step {
    data class Open(val app: String) : Step
    data class Settings(val page: String) : Step
    data class Dial(val number: String) : Step
    data class Sms(val number: String, val body: String) : Step
    data class Tap(val label: String) : Step
    data class Type(val text: String) : Step
    data class Scroll(val down: Boolean) : Step
    data class Global(val key: String) : Step
}

/** Offline rule-based planner. "then" chains steps; returns null unless every part is understood. */
object CommandParser {
    private val pages = "wifi|wi-fi|bluetooth|display|sound|battery|location|accessibility|notification|app"

    fun parse(input: String): List<Step>? {
        val parts = input.trim().trimEnd('.', '!', '?')
            .split(Regex("\\s+(?:and )?then\\s+", RegexOption.IGNORE_CASE))
        val steps = parts.map { one(it.trim()) ?: return null }
        return steps.ifEmpty { null }
    }

    private fun match(s: String, pattern: String) =
        Regex(pattern, RegexOption.IGNORE_CASE).matchEntire(s)?.groupValues

    private fun one(s: String): Step? {
        val low = s.lowercase()
        when (low) {
            "go back", "back" -> return Step.Global("back")
            "go home", "home" -> return Step.Global("home")
            "recents", "recent apps" -> return Step.Global("recents")
            "notifications", "show notifications", "open notifications" -> return Step.Global("notifications")
            "quick settings", "open quick settings" -> return Step.Global("quick")
            "scroll down" -> return Step.Scroll(true)
            "scroll up" -> return Step.Scroll(false)
            "settings", "open settings" -> return Step.Settings("")
        }
        match(s, "(?:open )?($pages) settings")?.let { return Step.Settings(it[1].lowercase()) }
        match(s, "(?:call|dial) (\\+?[\\d ]{3,})")?.let { return Step.Dial(it[1].replace(" ", "")) }
        val to = "(?:text|sms|message) "
        (match(s, to + "(\\+?\\d[\\d ]{2,}?) saying (.+)")
            ?: match(s, to + "(\\+?\\d[\\d ]{2,}) ([^\\d ].*)"))
            ?.let { return Step.Sms(it[1].replace(" ", ""), it[2]) }
        match(s, "(?:tap|click|press)(?: on)? (.+)")?.let { return Step.Tap(it[1]) }
        match(s, "type (.+)")?.let { return Step.Type(it[1]) }
        match(s, "(?:open|launch) (.+)")?.let { return Step.Open(it[1]) }
        return null
    }
}
