package me.rerere.rikkahub.data.ai.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Static tool sets used by interactive blacklist UI and unattended-safety policies.
 */
class ToolApprovalDefaultsTest {

    @Test
    fun `privilege-escalation tools are retained for unattended safety policy`() {
        assertTrue(ToolApprovalDefaults.isHardFloor("eval_javascript"))
        assertTrue(ToolApprovalDefaults.isHardFloor("keystore_decrypt"))
        assertTrue(ToolApprovalDefaults.isHardFloor("grant_directory_access"))
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp_add"))
        assertTrue(ToolApprovalDefaults.isHardFloor("nfc_write_tag"))
    }

    @Test
    fun `opaque mcp relayed tools are identified for unattended safety policy`() {
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp__server__do_something"))
        assertTrue(ToolApprovalDefaults.isHardFloor("mcp__"))
    }

    @Test
    fun `ordinary tools are not in the unattended safety set`() {
        // launch_activity is a normal side-effecting tool and is controlled by the blacklist.
        assertFalse(ToolApprovalDefaults.isHardFloor("launch_activity"))
        assertFalse(ToolApprovalDefaults.isHardFloor("read_file"))
        assertFalse(ToolApprovalDefaults.isHardFloor(""))
    }

    @Test
    fun `the recommended set still lists the classic side-effecting tools`() {
        assertTrue("launch_activity" in ToolApprovalDefaults.DANGEROUS_TOOLS)
        assertTrue("termux_run_command" in ToolApprovalDefaults.DANGEROUS_TOOLS)
        assertTrue("write_text_file" in ToolApprovalDefaults.DANGEROUS_TOOLS)
    }
}
