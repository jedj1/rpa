package me.rerere.rikkahub.data.petsprite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PetSpriteTest {

    @Test
    fun `builtins are complete and rectangular`() {
        for (sprite in kBuiltinPetSprites) {
            assertTrue(sprite.id.isNotBlank() && sprite.name.isNotBlank())
            for (frame in listOf("idle", "walk1", "walk2", "drag", "tap", "fall", "celebrate")) {
                val grid = sprite.frameOf(frame)
                assertTrue("${sprite.id}.$frame empty", grid.isNotEmpty())
                val widths = grid.map { it.length }.toSet()
                assertEquals("${sprite.id}.$frame ragged", 1, widths.size)
            }
        }
    }

    @Test
    fun `json roundtrip keeps frames and palette`() {
        val sprite = kBuiltinPetSprites.first()
        val encoded = PetSprite.json.encodeToString(PetSprite.serializer(), sprite)
        val decoded = PetSprite.json.decodeFromString(PetSprite.serializer(), encoded)
        assertEquals(sprite, decoded)
    }

    @Test
    fun `missing frames fall back to idle`() {
        val sprite = PetSprite(id = "x", name = "X", palette = mapOf("." to null), idle = listOf("....", "..k."))
        assertEquals(sprite.idle, sprite.frameOf("walk1"))
        assertEquals(sprite.idle, sprite.frameOf("drag"))
    }

    @Test
    fun `tool result parses into custom sprite`() {
        val sprite = kBuiltinPetSprites.first().copy(id = "custom-test", name = "Test")
        val raw = """
            {"ok":true,"action":"pet_sprite_created","message":"ok",
             "sprite":${PetSprite.json.encodeToString(PetSprite.serializer(), sprite)}}
        """.trimIndent()
        val parsed = PetSprite.tryParseFromToolResult(raw)
        assertNotNull(parsed)
        assertEquals("custom-test", parsed!!.id)
        assertTrue(parsed.isCustom)
    }

    @Test
    fun `tool result with hex palette colors parses into a custom sprite`() {
        // The tool emits palette colors as "#RRGGBB" strings; the model stores ARGB Longs.
        val raw = """
            {"ok":true,"action":"pet_sprite_created","message":"ok",
             "sprite":{"id":"custom-hex","name":"spd",
                       "palette":{".":null,"r":"#FF0000"},
                       "idle":["rr","rr"],"walk1":["rr","rr"],
                       "walk2":["rr","rr"],"drag":["rr","rr"],
                       "tap":["rr","rr"],"fall":["rr","rr"],"celebrate":["rr","rr"]}}
        """.trimIndent()
        val parsed = PetSprite.tryParseFromToolResult(raw)
        assertNotNull(parsed)
        assertEquals("custom-hex", parsed!!.id)
        assertEquals(0xFFFF0000L, parsed.palette["r"]!!.toLong())
        assertNull(parsed.palette["."])
        assertTrue(parsed.isCustom)
    }

    @Test
    fun `pixelizer builds a g x g sprite with synthesized frames from a synthetic image`() {
        // 64x64 image: solid red square on a white background.
        val size = 64
        val rgba = IntArray(size * size) { 0xFFFFFFFF.toInt() }
        for (y in 16 until 48) {
            for (x in 16 until 48) {
                rgba[y * size + x] = 0xFFE11D48.toInt()
            }
        }
        val sprite = pixelizeRgbaToPetSprite(
            rgba = rgba,
            width = size,
            height = size,
            id = "custom-t",
            name = "T",
            gridSize = 24,
        )
        assertNotNull(sprite)
        sprite!!
        assertEquals(24, sprite.idle.size)
        assertEquals(24, sprite.idle.first().length)
        assertEquals(24, sprite.walk1.size)
        assertEquals(24, sprite.fall.size)
        assertTrue(sprite.isCustom)
        // The red subject survives pixelization: some cell maps to a reddish palette color.
        val reddish = sprite.palette.values.filterNotNull().any { color ->
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            r > 180 && g < 120 && b < 140
        }
        assertTrue("subject color missing from palette", reddish)
    }
}
