package me.rerere.rikkahub.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiColorOverridesTest {
    @Test
    fun parseHexColor_handlesRgbAndArgb() {
        assertEquals(0xFF4F7942L, parseHexColor("#4F7942"))
        assertEquals(0xFF4F7942L, parseHexColor("4f7942"))
        assertEquals(0x80112233L, parseHexColor("#80112233"))
        assertEquals(0xFF000000L, parseHexColor("  #000000  "))
    }

    @Test
    fun parseHexColor_rejectsInvalid() {
        assertNull(parseHexColor(""))
        assertNull(parseHexColor("#12345"))
        assertNull(parseHexColor("#ZZZZZZ"))
        assertNull(parseHexColor("#1234567"))
    }
}
