package me.rerere.rikkahub.data.ai.tools

import me.rerere.workspace.WorkspaceCommandResult
import me.rerere.workspace.WorkspaceTreeEntry
import me.rerere.workspace.WorkspaceTreeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Coverage for [40] G1/G2 pure helpers in WorkspaceTools.kt:
 * - [String.isOutsideWritableRoots]: the writable-root prefix check, including the ".." smuggle fix.
 * - [formatWorkspaceTree]: the workspace_read_folder model-facing text renderer.
 */
class WorkspaceToolsTest {

    @Test
    fun `clean path inside a writable root is not outside`() {
        assertFalse("/workspace/notes.txt".isOutsideWritableRoots())
        assertFalse("/tmp/scratch".isOutsideWritableRoots())
        assertFalse("/workspace".isOutsideWritableRoots())
        // /skills is a writable safe zone as of upstream 019c46aee.
        assertFalse("/skills/foo".isOutsideWritableRoots())
    }

    @Test
    fun `path outside every writable root is outside`() {
        assertTrue("/etc/passwd".isOutsideWritableRoots())
        assertTrue("/var/log/x".isOutsideWritableRoots())
    }

    @Test
    fun `dotdot smuggle attempt is treated as outside even with a writable prefix`() {
        assertTrue("/workspace/../etc/x".isOutsideWritableRoots())
        assertTrue("/tmp/../../etc/passwd".isOutsideWritableRoots())
    }

    @Test
    fun `formatWorkspaceTree renders empty directory`() {
        val text = formatWorkspaceTree("/workspace", WorkspaceTreeResult(entries = emptyList(), truncated = false))
        assertEquals("/workspace/ (empty)", text)
    }

    @Test
    fun `formatWorkspaceTree indents nested entries by depth`() {
        val result = WorkspaceTreeResult(
            entries = listOf(
                WorkspaceTreeEntry(path = "src", name = "src", isDirectory = true, sizeBytes = 0, depth = 1),
                WorkspaceTreeEntry(path = "src/a.txt", name = "a.txt", isDirectory = false, sizeBytes = 12, depth = 2),
                WorkspaceTreeEntry(path = "b.txt", name = "b.txt", isDirectory = false, sizeBytes = 3, depth = 1),
            ),
            truncated = false,
        )

        val text = formatWorkspaceTree("/workspace", result)

        assertEquals(
            """
            /workspace/
              src/
                a.txt (12 bytes)
              b.txt (3 bytes)
            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `formatWorkspaceTree appends a truncation notice when capped`() {
        val result = WorkspaceTreeResult(
            entries = listOf(
                WorkspaceTreeEntry(path = "a.txt", name = "a.txt", isDirectory = false, sizeBytes = 1, depth = 1),
            ),
            truncated = true,
        )

        val text = formatWorkspaceTree("/workspace", result)

        assertTrue(text.contains("truncated"))
        assertTrue(text.endsWith("truncated: showing 1 entries; narrow the path for a complete listing)"))
    }
    @Test
    fun `parseGrepOutput parses path-line-text and skips unparseable lines`() {
        val out = "/workspace/a.kt:12:val x = 1\n" +
            "some noise line\n" +
            "/tmp/b.md:3:hello: world\n" +
            "\n"
        val matches = parseGrepOutput(out)
        assertEquals(2, matches.size)
        assertEquals("/workspace/a.kt", matches[0].path)
        assertEquals(12L, matches[0].line)
        assertEquals("val x = 1", matches[0].text)
        // 文件名/内容带冒号: 第二段必须是行号
        assertEquals(3L, matches[1].line)
        assertEquals("hello: world", matches[1].text)
        assertEquals("/tmp/b.md", matches[1].path)
    }

    @Test
    fun `parseGrepOutput caps long matched lines`() {
        val long = "x".repeat(1000)
        val matches = parseGrepOutput("/workspace/big.txt:1:$long")
        assertEquals(240, matches.single().text.length)
    }

    @Test
    fun `formatSearchResult reports no matches on empty grep output`() {
        val result = WorkspaceCommandResult(exitCode = 1, stdout = "", stderr = "")
        val text = formatSearchResult("/workspace", "needle", result)
        assertEquals("No matches for \"needle\" under /workspace", text)
    }

    @Test
    fun `formatSearchResult lists matches and truncation notice`() {
        val result = WorkspaceCommandResult(
            exitCode = 0,
            stdout = "/workspace/a.kt:1:fun main() {}\n/workspace/a.kt:2:// hit\n",
            stderr = "",
            truncated = true,
        )
        val text = formatSearchResult("/workspace", "fun", result)
        assertTrue(text.startsWith("Found 2 matches for \"fun\" under /workspace:"))
        assertTrue(text.contains("/workspace/a.kt:1: fun main() {}"))
        assertTrue(text.endsWith("... (output truncated; narrow the path or refine the query)"))
    }
}

