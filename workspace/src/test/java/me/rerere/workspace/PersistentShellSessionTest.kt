package me.rerere.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Coverage for the pure helpers of [PersistentShellSession]: the stdin command wrapper,
 * shell quoting, and sentinel parsing. Process wiring itself is exercised on-device.
 */
class PersistentShellSessionTest {

    @Test
    fun `wrapCommand quotes cwd and command and appends sentinel printf`() {
        val cmd = PersistentShellSession.wrapCommand("ls -la", "/workspace/sub", "__RIKKA_DONE_abc__")
        assertEquals(
            "cd -- '/workspace/sub' && eval 'ls -la'; printf '\\n%s:%d:\\n' '__RIKKA_DONE_abc__' \$?",
            cmd,
        )
    }

    @Test
    fun `wrapCommand escapes single quotes`() {
        val cmd = PersistentShellSession.wrapCommand("echo 'hi'", "/workspace", "S")
        assert(cmd.startsWith("cd -- '/workspace' && eval 'echo '\"'\"'hi'\"'\"''"))
    }

    @Test
    fun `parseExit reads exit code from sentinel line only`() {
        assertEquals(0, PersistentShellSession.parseExit("__RIKKA_DONE_abc__:0:", "__RIKKA_DONE_abc__"))
        assertEquals(127, PersistentShellSession.parseExit("__RIKKA_DONE_abc__:127:", "__RIKKA_DONE_abc__"))
        assertNull(PersistentShellSession.parseExit("total 48K", "__RIKKA_DONE_abc__"))
        assertNull(PersistentShellSession.parseExit("__RIKKA_DONE_abc__", "__RIKKA_DONE_abc__"))
    }

    @Test
    fun `parseExit does not match a different session sentinel`() {
        assertNull(
            PersistentShellSession.parseExit("__RIKKA_DONE_other__:0:", "__RIKKA_DONE_abc__"),
        )
    }
}
