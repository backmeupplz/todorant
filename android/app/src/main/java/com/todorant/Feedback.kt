package com.todorant

/**
 * *Send feedback…*: the email every app opens, word for word the same in the iOS app (`Feedback` in Ui.swift) and the web app
 * (`feedbackMail` in web/src/ui/kit.tsx). FeedbackTest and the iOS LogicTests pin the same text, the web's case included. The details are only the app, the system, the device model and
 * the language, never the account, its email or a todo.
 */
object Feedback {
    /** todorant.com's footer and the apps' Support dialogs give this address */
    const val ADDRESS = "n@borodutch.com"

    /** [body]: two empty lines to write in, then `--` and the details; [text]: what's copied when no mail app opens */
    data class Mail(val subject: String, val body: String, val url: String, val text: String)

    /** Empty fields are left out of the details */
    fun mail(platform: String, version: String, build: String, system: String, device: String, language: String): Mail {
        val v = if (version.isEmpty()) "" else " $version"
        val subject = "Todorant feedback ($platform$v)"
        val app = "Todorant $platform$v" + if (build.isEmpty()) "" else " ($build)"
        val details = listOf("App" to app, "System" to system, "Device" to device, "Language" to language)
            .filter { it.second.isNotEmpty() }
            .joinToString("") { "${it.first}: ${it.second}\n" }
        val body = "\n\n--\n$details"
        val url = "mailto:$ADDRESS?subject=${encode(subject)}&body=${encode(body.replace("\n", "\r\n"))}"
        return Mail(subject, body, url, "To: $ADDRESS\nSubject: $subject\n\n$details")
    }

    /** Percent-encodes all but RFC 3986's unreserved characters, as mailto: needs (Uri.encode isn't there in unit tests) */
    private fun encode(s: String) = s.toByteArray(Charsets.UTF_8).joinToString("") {
        val c = it.toInt() and 0xff
        if (c.toChar() in 'A'..'Z' || c.toChar() in 'a'..'z' || c.toChar() in '0'..'9' || c.toChar() in "-._~") c.toChar().toString()
        else "%%%02X".format(c)
    }
}
