package me.rerere.rikkahub.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotLookTest {
    private val json = Json { encodeDefaults = false }

    @Test
    fun `character avatar roundtrips through the sealed hierarchy`() {
        val avatar: Avatar = Avatar.Character(BotLook(shape = BotShape.HEART, tint = BotTint.PINK))
        val encoded = json.encodeToString(Avatar.serializer(), avatar)
        assertTrue(encoded.contains("Character"))
        val decoded = json.decodeFromString(Avatar.serializer(), encoded)
        val look = (decoded as Avatar.Character).look
        assertEquals(BotShape.HEART, look.shape)
        assertEquals(BotTint.PINK, look.tint)
    }

    @Test
    fun `defaults use the MD3 working cycle`() {
        val look = BotLook()
        assertEquals(BotShape.CIRCLE, look.shape)
        assertEquals(BotTint.THEME, look.tint)
        assertEquals(BotLook.DEFAULT_WORKING_SHAPES, look.workingShapes)
    }

    @Test
    fun `toggle adds then removes a working shape`() {
        var look = BotLook(workingShapes = listOf(BotShape.GEM, BotShape.PILL))
        look = look.toggleWorking(BotShape.HEART)
        assertTrue(BotShape.HEART in look.workingShapes)
        look = look.toggleWorking(BotShape.HEART)
        assertFalse(BotShape.HEART in look.workingShapes)
    }

    @Test
    fun `toggle never drops below the minimum`() {
        val look = BotLook(workingShapes = listOf(BotShape.GEM, BotShape.PILL))
        // Removing from a 2-shape list must be a no-op.
        assertEquals(look, look.toggleWorking(BotShape.GEM))
    }

    @Test
    fun `a non-character avatar never encodes a Character discriminator`() {
        val encoded = json.encodeToString(Avatar.serializer(), Avatar.Emoji("🤖"))
        assertFalse(encoded.contains("Character"))
        // And the other variants still decode.
        assertEquals(Avatar.Emoji("🤖"), json.decodeFromString(Avatar.serializer(), encoded))
        assertNull((Avatar.Dummy as? Avatar.Character))
    }
}
