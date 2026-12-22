package com.dex.dw.assistant

/** A small model guesses, so its command must be backed by words the user actually said. */
object OfflineGuard {
    private val actions = Regex(
        "\\b(open|launch|torch|flash|light|dark|volume|loud|quiet|sound|hear|nois|wifi|wi-fi|internet|" +
            "hotspot|bluetooth|timer|remind|minute|wake|search|find|look|watch|play|show|youtube|" +
            "google|navigate|home|close|exit|leave)", RegexOption.IGNORE_CASE
    )

    fun mayBeAction(request: String) = actions.containsMatchIn(request)

    fun allows(step: Step?, request: String): Boolean {
        val text = request.lowercase()
        fun said(words: String) = Regex("\\b($words)").containsMatchIn(text)
        return when (step) {
            is Step.Torch -> said("torch|flash|light|dark")
            is Step.Volume -> said("volume|loud|quiet|sound|hear|nois")
            is Step.Switch -> said(if (step.page.startsWith("wi")) "wifi|wi-fi|internet" else step.page)
            is Step.Timer -> said("timer|remind|minute|wake") && text.any { it.isDigit() }
            is Step.Open -> text.contains(step.app.lowercase())
            is Step.Web -> said("search|find|look|watch|play|show|youtube|google|navigate")
            is Step.Global -> step.key == "home" && said("home|close|exit|leave")
            else -> false
        }
    }
}
