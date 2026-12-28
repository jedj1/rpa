package me.rerere.rikkahub.data.ai.limits

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ConversationPlanModeTest {

    @Test
    fun `disabled by default`() {
        assertFalse(ConversationPlanMode.isEnabled(Uuid.random()))
    }

    @Test
    fun `set toggle round trip`() {
        val id = Uuid.random()
        ConversationPlanMode.set(id, true)
        assertTrue(ConversationPlanMode.isEnabled(id))
        ConversationPlanMode.set(id, false)
        assertFalse(ConversationPlanMode.isEnabled(id))
    }

    @Test
    fun `read-only tools allowed`() {
        assertTrue(ConversationPlanMode.allowsTool("read_file", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("list_files", null))
        assertTrue(ConversationPlanMode.allowsTool("search_web", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("find_node", null))
        // GET web_fetch is a pure read
        assertTrue(ConversationPlanMode.allowsTool("web_fetch", """{"url":"https://x.com","method":"GET"}"""))
    }

    @Test
    fun `write tools blocked`() {
        assertFalse(ConversationPlanMode.allowsTool("write_text_file", "{}"))
        assertFalse(ConversationPlanMode.allowsTool("termux_run_command", "{}"))
        assertFalse(ConversationPlanMode.allowsTool("send_sms_intent", "{}"))
        assertFalse(ConversationPlanMode.allowsTool("delete_file", "{}"))
        // POST web_fetch is a write
        assertFalse(ConversationPlanMode.allowsTool("web_fetch", """{"url":"https://x.com","method":"POST"}"""))
    }

    @Test
    fun `plan coordination tools allowed`() {
        assertTrue(ConversationPlanMode.allowsTool("ask_user", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("subagent_dispatch", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("subagent_send", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("recommend_model", "{}"))
        assertTrue(ConversationPlanMode.allowsTool("show_toast", "{}"))
    }

    @Test
    fun `mcp tools blocked`() {
        assertFalse(ConversationPlanMode.allowsTool("mcp__gh__actions_list", "{}"))

    }

    @Test
    fun `empty name blocked`() {
        assertFalse(ConversationPlanMode.allowsTool("", "{}"))
        assertFalse(ConversationPlanMode.allowsTool("   ", null))
    }

    @Test
    fun `refusal envelope names the tool and plan mode`() {
        val env = ConversationPlanMode.refusalEnvelope("write_text_file")
        assertTrue(env.contains("plan_mode_blocked"))
        assertTrue(env.contains("write_text_file"))
    }
}
