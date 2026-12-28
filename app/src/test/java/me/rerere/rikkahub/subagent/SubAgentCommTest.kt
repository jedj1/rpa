package me.rerere.rikkahub.subagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAgentCommTest {

    @Test
    fun `agent notice lands in parent queue with framing`() {
        val parent = "11111111-1111-1111-1111-111111111111"
        assertTrue(SubAgentComm.pushToParent(parent, "premise is wrong"))
        val notes = SubAgentComm.drainFromParent(parent)
        assertEquals(1, notes.size)
        assertTrue(notes[0].contains("MID-RUN note"))
        assertTrue(notes[0].contains("premise is wrong"))
        // drained empty
        assertTrue(SubAgentComm.drainFromParent(parent).isEmpty())
    }

    @Test
    fun `bad parent id refused`() {
        assertFalse(SubAgentComm.pushToParent("not-a-uuid", "x"))
        assertTrue(SubAgentComm.drainFromParent("not-a-uuid").isEmpty())
    }

    @Test
    fun `blank notices ignored`() {
        val parent = "22222222-2222-2222-2222-222222222222"
        // The store is a process-wide singleton shared by every test in the class — clear
        // this conversation's queue first so earlier tests' notices can't leak in.
        SubAgentComm.drainFromParent(parent)
        assertFalse(SubAgentComm.pushToParent(parent, "   "))
        assertTrue(SubAgentComm.drainFromParent(parent).isEmpty())
    }

    @Test
    fun `parent queue caps at twenty keeping newest`() {
        val parent = "33333333-3333-3333-3333-333333333333"
        SubAgentComm.drainFromParent(parent)
        for (i in 1..25) SubAgentComm.pushToParent(parent, "note $i")
        val notes = SubAgentComm.drainFromParent(parent)
        assertEquals(20, notes.size)
        assertTrue(notes.first().contains("note 6"))
        assertTrue(notes.last().contains("note 25"))
    }

    @Test
    fun `dispatcher message framing`() {
        // pushToChild framing is private; verify via sendToChild in the registry-less paths:
        // unregistered child must be refused, not delivered.
        val child = "44444444-4444-4444-4444-444444444444"
        val registry = SubAgentRegistry()
        val result = SubAgentComm.sendToChild(child, "course correct", registry)
        assertTrue(result is SubAgentComm.SendResult.NotASubAgent)
        assertTrue(SubAgentComm.drainAll(child).isEmpty())
    }

    @Test
    fun `unregistered child has no parent`() {
        assertNull(SubAgentComm.parentChatIdForChild("55555555-5555-5555-5555-555555555555"))
    }
}
