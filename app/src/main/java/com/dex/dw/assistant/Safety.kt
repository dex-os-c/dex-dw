package com.dex.dw.assistant

/** Rules the language model cannot talk its way past. */
object Safety {
    private val send = Regex("^(tap|click|press) .*\\bsend\\b", RegexOption.IGNORE_CASE)
    private val privateApps =
        Regex("systemui|bank|paisa|phonepe|paytm|wallet|upi|password|authenticator", RegexOption.IGNORE_CASE)

    fun needsConfirm(command: String) = send.containsMatchIn(command.trim())

    /** Screens of these packages are never described to the cloud model. */
    fun isPrivate(packageName: String) = privateApps.containsMatchIn(packageName)
}
