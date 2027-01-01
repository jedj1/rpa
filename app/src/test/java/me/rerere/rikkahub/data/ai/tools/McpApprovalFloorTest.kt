package me.rerere.rikkahub.data.ai.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MCP management and arbitrary-code tools remain identified as unattended-risk surfaces, while
 * their interactive approval follows the global Auto / Semi / Manual policy like every tool.
 *
 * The other MCP control writes are ordinary side-effecting tools: they are offered in the
 * recommended blacklist set, so the user can make them ask, but nothing forces it.
 */
class McpApprovalFloorTest {

    @Test
    fun `mcp_add and mcp_update are retained in unattended safety set`() {
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp_add"))
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp_update"))
    }

    @Test
    fun `eval_javascript is retained in unattended safety set`() {
        assertTrue(ToolApprovalDefaults.isHardFloor("eval_javascript"))
        assertTrue("eval_javascript" in ToolApprovalDefaults.DANGEROUS_TOOLS)
    }

    @Test
    fun `other mcp control writes are not in the safety set but are recommended`() {
        for (name in listOf("mcp_delete", "mcp_set_enabled", "mcp_set_tool_approval")) {
            assertFalse(name, ToolApprovalDefaults.isHardFloor(name))
            assertTrue("$name should be offered in the recommended set", name in ToolApprovalDefaults.DANGEROUS_TOOLS)
        }
    }

    @Test
    fun `read-only mcp control tools are not in the safety set`() {
        for (name in listOf("mcp_list", "mcp_get", "mcp_test", "mcp_list_tools")) {
            assertFalse(name, ToolApprovalDefaults.isHardFloor(name))
        }
    }

    @Test
    fun `any relayed mcp tool is identified for unattended safety`() {
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp__server__anything"))
    }
}
