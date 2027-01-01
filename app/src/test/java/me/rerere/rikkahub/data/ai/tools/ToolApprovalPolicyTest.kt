package me.rerere.rikkahub.data.ai.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mode-era approval decision, exercised as a pure function so the whole matrix runs on
 * a bare JVM. Ordering matters and each branch gets its own case.
 *
 * Formerly locked privilege-escalation and relayed MCP tools follow the same interactive
 * Auto / Semi / Manual policy as every other tool.
 */
class ToolApprovalPolicyTest {

    private fun decide(
        toolName: String,
        blacklist: Set<String> = emptySet(),
        mode: ApprovalMode = ApprovalMode.SEMI,
        headless: Boolean = false,
        allowedForChat: Boolean = false,
    ): Boolean = ToolApprovalPolicy.shouldAutoApprove(
        toolName = toolName,
        blacklist = blacklist,
        mode = mode,
        headless = headless,
        allowedForChat = allowedForChat,
    )

    // --- AUTO mode ---

    @Test
    fun `auto approves an ordinary tool`() {
        assertTrue(decide("read_file", mode = ApprovalMode.AUTO))
    }

    @Test
    fun `auto ignores the blacklist`() {
        assertTrue(decide("termux_run_command", blacklist = setOf("termux_run_command"), mode = ApprovalMode.AUTO))
    }

    @Test
    fun `auto waives the named floor`() {
        assertTrue(decide("eval_javascript", mode = ApprovalMode.AUTO))
        assertTrue(decide("grant_directory_access", mode = ApprovalMode.AUTO))
        assertTrue(decide("mcp_add", mode = ApprovalMode.AUTO))
    }

    @Test
    fun `auto waives relayed mcp tools`() {
        assertTrue(decide("mcp__server__tool", mode = ApprovalMode.AUTO))
    }

    // --- SEMI mode (blacklist) ---

    @Test
    fun `semi auto-approves an ordinary tool`() {
        assertTrue(decide("read_file", mode = ApprovalMode.SEMI))
    }

    @Test
    fun `semi asks for a blacklisted tool`() {
        assertFalse(decide("termux_run_command", blacklist = setOf("termux_run_command"), mode = ApprovalMode.SEMI))
    }

    @Test
    fun `semi only affects the named tool`() {
        val blacklist = setOf("termux_run_command")
        assertFalse(decide("termux_run_command", blacklist = blacklist, mode = ApprovalMode.SEMI))
        assertTrue(decide("ssh_exec", blacklist = blacklist, mode = ApprovalMode.SEMI))
    }

    // --- MANUAL mode ---

    @Test
    fun `manual asks for an ordinary tool`() {
        assertFalse(decide("read_file", mode = ApprovalMode.MANUAL))
    }

    @Test
    fun `manual asks for a blacklisted tool`() {
        assertFalse(decide("termux_run_command", blacklist = setOf("termux_run_command"), mode = ApprovalMode.MANUAL))
    }

    @Test
    fun `manual allows a chat-granted tool`() {
        assertTrue(decide("read_file", mode = ApprovalMode.MANUAL, allowedForChat = true))
    }

    // --- formerly locked tools follow the regular mode policy ---

    @Test
    fun `formerly locked tools follow semi blacklist`() {
        val names = listOf("eval_javascript", "grant_directory_access", "mcp_add", "mcp__server__tool")
        names.forEach { name ->
            assertTrue("$name should auto-approve when not blacklisted", decide(name, mode = ApprovalMode.SEMI))
            assertFalse("$name should ask when blacklisted", decide(name, blacklist = setOf(name), mode = ApprovalMode.SEMI))
        }
    }

    @Test
    fun `formerly locked tools follow manual mode`() {
        assertFalse(decide("eval_javascript", mode = ApprovalMode.MANUAL))
        assertFalse(decide("mcp__server__tool", mode = ApprovalMode.MANUAL))
    }

    // --- "allow for this chat" ---

    @Test
    fun `a chat grant suppresses a blacklisted tool in semi`() {
        assertTrue(
            decide("termux_run_command", blacklist = setOf("termux_run_command"), mode = ApprovalMode.SEMI, allowedForChat = true)
        )
    }

    @Test
    fun `a chat grant allows a tool in manual mode`() {
        // The grant is an explicit allow-for-this-chat decision and is checked before the mode.
        assertTrue(decide("eval_javascript", allowedForChat = true, mode = ApprovalMode.AUTO))
        assertTrue(decide("mcp__server__tool", allowedForChat = true, mode = ApprovalMode.MANUAL))
    }

    @Test
    fun `auto waives the named floor even for mcp management tools`() {
        assertTrue(decide("mcp_add", mode = ApprovalMode.AUTO))
        assertTrue(decide("mcp_update", mode = ApprovalMode.AUTO))
    }

    // --- headless (no approval channel) ---

    @Test
    fun `headless auto-approves everything including the floor`() {
        assertTrue(decide("eval_javascript", headless = true, mode = ApprovalMode.MANUAL))
        assertTrue(decide("mcp__server__tool", headless = true, mode = ApprovalMode.SEMI))
    }

    @Test
    fun `headless overrides manual`() {
        assertTrue(decide("read_file", headless = true, mode = ApprovalMode.MANUAL))
    }

    // --- ask_user / request_secret (human-input tools) ---

    @Test
    fun `ask_user asks when not headless`() {
        assertFalse(decide("ask_user", mode = ApprovalMode.AUTO))
        assertFalse(decide("ask_user", mode = ApprovalMode.MANUAL))
    }

    @Test
    fun `ask_user auto-approves when headless`() {
        assertTrue(decide("ask_user", headless = true))
    }

    @Test
    fun `request_secret asks when not headless`() {
        assertFalse(decide("request_secret", mode = ApprovalMode.AUTO))
        assertFalse(decide("request_secret", mode = ApprovalMode.MANUAL))
        assertFalse(decide("request_secret", mode = ApprovalMode.SEMI))
    }

    @Test
    fun `request_secret auto-approves when headless`() {
        // Headless then hits the tool body which returns request_secret_unavailable.
        assertTrue(decide("request_secret", headless = true))
    }
}
