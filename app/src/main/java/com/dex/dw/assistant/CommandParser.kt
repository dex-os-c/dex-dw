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
    data class Toggle(val label: String, val on: Boolean) : Step
    data class Switch(val page: String, val on: Boolean) : Step
    data class Sim(val slot: Int) : Step
    data class Web(val url: String) : Step
    data class Torch(val on: Boolean) : Step
    data class Volume(val up: Boolean) : Step
    data class Timer(val minutes: Int, val label: String = "") : Step
    data class Alarm(val hour: Int, val minute: Int) : Step
}

/** Offline rule-based planner. "then" chains steps; returns null unless every part is understood. */
object CommandParser {
    private val pages = "hotspot|wifi|wi-fi|bluetooth|display|sound|battery|location|accessibility|notification|app"

    fun parse(input: String): List<Step>? {
        // "type cats\n" means press Enter, not type a backslash and n.
        val typed = input.trimStart()
        if (typed.startsWith("type ", ignoreCase = true) && (typed.endsWith("\n") || typed.endsWith("\\n"))) {
            val text = typed.substring(5).removeSuffix("\\n").trim()
            return listOf(Step.Type(text), Step.Global("enter"))
        }
        val parts = input.trim().trimEnd('.', '!', '?').replace(Regex("\\bthe ", RegexOption.IGNORE_CASE), "")
            .split(Regex("\\s+(?:and )?then\\s+", RegexOption.IGNORE_CASE))
        val steps = parts.map { one(it.trim()) ?: return null }
        return steps.ifEmpty { null }
    }

    private fun compact(who: String) =
        if (who.matches(Regex("\\+?[\\d -]+"))) who.filter { it.isDigit() || it == '+' } else who

    private fun match(s: String, pattern: String) =
        Regex(pattern, RegexOption.IGNORE_CASE).matchEntire(s)?.groupValues

    private fun one(s: String): Step? {
        val low = s.lowercase()
        when (low) {
            "enter", "press enter" -> return Step.Global("enter")
            "wait" -> return Step.Global("wait")
            "go back", "back" -> return Step.Global("back")
            "go home", "home" -> return Step.Global("home")
            "recents", "recent apps" -> return Step.Global("recents")
            "notifications", "show notifications", "open notifications" -> return Step.Global("notifications")
            "quick settings", "open quick settings" -> return Step.Global("quick")
            "scroll down" -> return Step.Scroll(true)
            "scroll up" -> return Step.Scroll(false)
            "settings", "open settings" -> return Step.Settings("")
        }
        match(s, "(?:turn|switch) (on|off) (?:my |mobile )?(hotspot|wifi|wi-fi|bluetooth)")
            ?.let { return Step.Switch(it[2].lowercase(), it[1].lowercase() == "on") }
        match(s, "(?:turn|switch) (?:my |mobile )?(hotspot|wifi|wi-fi|bluetooth) (on|off)")
            ?.let { return Step.Switch(it[1].lowercase(), it[2].lowercase() == "on") }
        match(s, "toggle (.+) (on|off)")?.let { return Step.Toggle(it[1], it[2].lowercase() == "on") }
        match(s, "use sim (1|2|one|two)")
            ?.let { return Step.Sim(if (it[1] == "1" || it[1].lowercase() == "one") 0 else 1) }
        match(s, "remind me to (.+) in (\\d{1,3}) minutes?")?.let { return Step.Timer(it[2].toInt(), it[1]) }
        match(s, "(?:set (?:an )?alarm (?:for |at )?|wake me (?:up )?at )(\\d{1,2})(?::(\\d{2}))? ?(a\\.?m\\.?|p\\.?m\\.?)?")?.let {
            var hour = it[1].toInt()
            val half = it[3].lowercase()
            if (half.startsWith("p") && hour < 12) hour += 12
            if (half.startsWith("a") && hour == 12) hour = 0
            val minute = it[2].toIntOrNull() ?: 0
            if (hour < 24 && minute < 60) return Step.Alarm(hour, minute)
        }
        fun enc(q: String) = java.net.URLEncoder.encode(q, "UTF-8")
        match(s, "(?:torch|flashlight) (on|off)")?.let { return Step.Torch(it[1].lowercase() == "on") }
        match(s, "volume (up|down)")?.let { return Step.Volume(it[1].lowercase() == "up") }
        match(s, "set (?:a )?timer (?:for )?(\\d{1,3}) minutes?")?.let { return Step.Timer(it[1].toInt()) }
        match(s, "(?:youtube|search youtube for) (.+)")
            ?.let { return Step.Web("https://www.youtube.com/results?search_query=" + enc(it[1])) }
        match(s, "(?:search|google)(?: for)? (.+)")
            ?.let { return Step.Web("https://www.google.com/search?q=" + enc(it[1])) }
        match(s, "navigate to (.+)")?.let { return Step.Web("google.navigation:q=" + enc(it[1])) }
        match(s, "(?:open )?($pages) settings")?.let { return Step.Settings(it[1].lowercase()) }
        match(s, "(?:call|dial) (.+)")?.let { return Step.Dial(compact(it[1])) }
        val to = "(?:text|sms|message) "
        (match(s, to + "(.+?) saying (.+)")
            ?: match(s, to + "(\\+?\\d[\\d ]{2,}) ([^\\d ].*)"))
            ?.let { return Step.Sms(compact(it[1]), it[2]) }
        match(s, "(?:tap|click|press)(?: on)? (.+)")?.let { return Step.Tap(it[1]) }
        match(s, "type (.+)")?.let { return Step.Type(it[1]) }
        match(s, "(?:open|launch) (.+)")?.let { return Step.Open(it[1]) }
        return null
    }
}
