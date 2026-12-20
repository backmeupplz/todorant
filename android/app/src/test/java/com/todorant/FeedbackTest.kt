package com.todorant

import org.junit.Assert.assertEquals
import org.junit.Test

/** The feedback email; ios/Tests/LogicTests.swift pins the same text for iOS's copy of the builder */
class FeedbackTest {
    @Test
    fun sameEmailEverywhere() {
        val mail = Feedback.mail("Android", "2.2.19", "5000021", "Android 15", "Google Pixel 9", "pt-br")
        assertEquals("Todorant feedback (Android 2.2.19)", mail.subject)
        assertEquals("\n\n--\nApp: Todorant Android 2.2.19 (5000021)\nSystem: Android 15\nDevice: Google Pixel 9\nLanguage: pt-br\n", mail.body)
        assertEquals(
            "mailto:n@borodutch.com?subject=Todorant%20feedback%20%28Android%202.2.19%29" +
                "&body=%0D%0A%0D%0A--%0D%0AApp%3A%20Todorant%20Android%202.2.19%20%285000021%29%0D%0ASystem%3A%20Android%2015" +
                "%0D%0ADevice%3A%20Google%20Pixel%209%0D%0ALanguage%3A%20pt-br%0D%0A",
            mail.url,
        )
        assertEquals(
            "To: n@borodutch.com\nSubject: Todorant feedback (Android 2.2.19)\n\n" +
                "App: Todorant Android 2.2.19 (5000021)\nSystem: Android 15\nDevice: Google Pixel 9\nLanguage: pt-br\n",
            mail.text,
        )
        // Empty fields are left out; non-ASCII is UTF-8 percent-encoded
        val web = Feedback.mail("Web", "", "", "Chrome 131 on macOS", "", "zh-Hans")
        assertEquals("Todorant feedback (Web)", web.subject)
        assertEquals("\n\n--\nApp: Todorant Web\nSystem: Chrome 131 on macOS\nLanguage: zh-Hans\n", web.body)
        assertEquals("%C3%A9", Feedback.mail("é", "", "", "", "", "").url.substringAfter("%28").substringBefore("%29"))
    }
}
