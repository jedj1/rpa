package me.rerere.rikkahub.data.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionCardPayloadTest {
    @Test
    fun parse_extractsValidFieldsAndDropsUnsafeUrls() {
        val ok = ActionCardPayloadParser.parse(
            """{"metric":"₦42,500","url":"https://example.com/item","prompt":"Summarize price drop","action_label":"Check"}"""
        )
        assertEquals("₦42,500", ok.metric)
        assertEquals("https://example.com/item", ok.url)
        assertEquals("Summarize price drop", ok.prompt)
        assertEquals("Check", ok.actionLabel)

        val unsafe = ActionCardPayloadParser.parse("""{"url":"javascript:alert(1)"}""")
        assertNull(unsafe.url)

        val empty = ActionCardPayloadParser.parse("not json")
        assertNull(empty.metric)
        assertNull(empty.url)
        assertNull(empty.prompt)
    }
}
