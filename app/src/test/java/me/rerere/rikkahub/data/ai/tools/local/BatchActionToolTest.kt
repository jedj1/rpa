package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchActionToolTest {

    @Test
    fun `parses valid steps with their args`() {
        val input = Json.parseToJsonElement(
            """{"actions":[{"tool":"tap","x":1,"y":2},{"tool":"set_text","text":"hi"}]}"""
        )
        val parsed = parseBatchActions(input)
        assertTrue(parsed is BatchParseResult.Ok)
        parsed as BatchParseResult.Ok
        assertEquals(listOf("tap", "set_text"), parsed.steps.map { it.tool })
        assertEquals(2, parsed.steps[1].args.size)
    }

    @Test
    fun `rejects non array actions`() {
        val parsed = parseBatchActions(Json.parseToJsonElement("""{"actions":"tap"}"""))
        assertTrue(parsed is BatchParseResult.Err)
    }

    @Test
    fun `rejects empty actions`() {
        val parsed = parseBatchActions(Json.parseToJsonElement("""{"actions":[]}"""))
        assertTrue(parsed is BatchParseResult.Err)
    }

    @Test
    fun `rejects tools outside the whitelist`() {
        val parsed = parseBatchActions(
            Json.parseToJsonElement("""{"actions":[{"tool":"delete_file","path":"/"}]}""")
        )
        assertTrue(parsed is BatchParseResult.Err)
        assertTrue((parsed as BatchParseResult.Err).message.contains("not batchable"))
    }

    @Test
    fun `rejects missing tool field`() {
        val parsed = parseBatchActions(Json.parseToJsonElement("""{"actions":[{"x":1}]}"""))
        assertTrue(parsed is BatchParseResult.Err)
        assertTrue((parsed as BatchParseResult.Err).message.contains("tool is required"))
    }

    @Test
    fun `rejects over cap step count`() {
        val steps = (1..BATCH_MAX_STEPS + 1).joinToString(",") { """{"tool":"tap","x":0,"y":0}""" }
        val parsed = parseBatchActions(Json.parseToJsonElement("""{"actions":[$steps]}"""))
        assertTrue(parsed is BatchParseResult.Err)
        assertTrue((parsed as BatchParseResult.Err).message.contains("at most"))
    }
}
