package me.rerere.rikkahub.subagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAgentDispatchProfileTest {

    @Test
    fun `NEVER disables dispatch`() {
        assertFalse(SubAgentDispatchProfileRules.isDispatchEnabled(SubAgentDispatchProfile.NEVER))
    }

    @Test
    fun `all non-NEVER profiles enable dispatch`() {
        SubAgentDispatchProfile.entries.filter { it != SubAgentDispatchProfile.NEVER }.forEach {
            assertTrue("$it should enable dispatch", SubAgentDispatchProfileRules.isDispatchEnabled(it))
        }
    }

    @Test
    fun `NEVER caps are all zero`() {
        val c = SubAgentDispatchProfileRules.caps(SubAgentDispatchProfile.NEVER)
        assertEquals(0, c.globalCap)
        assertEquals(0, c.perAssistantCap)
        assertEquals(0L, c.slotWaitMs)
    }

    @Test
    fun `NORMAL matches old compiled defaults`() {
        val c = SubAgentDispatchProfileRules.caps(SubAgentDispatchProfile.NORMAL)
        assertEquals(30, c.globalCap)
        assertEquals(3, c.perAssistantCap)
        assertEquals(30_000L, c.slotWaitMs)
        assertEquals(30, c.maxTripsCeiling)
        assertEquals(1800, c.timeoutCeilingSec)
    }

    @Test
    fun `UNLEASHED is the maximum`() {
        val c = SubAgentDispatchProfileRules.caps(SubAgentDispatchProfile.UNLEASHED)
        assertEquals(1_000_000, c.globalCap)
        assertEquals(1_000_000, c.perAssistantCap)
        assertEquals(120_000L, c.slotWaitMs)
        assertEquals(SubAgentDefaults.MAX_MAX_TRIPS, c.maxTripsCeiling)
        assertEquals(SubAgentDefaults.MAX_TIMEOUT_SECONDS, c.timeoutCeilingSec)
    }

    @Test
    fun `ASSIST is conservative`() {
        val c = SubAgentDispatchProfileRules.caps(SubAgentDispatchProfile.ASSIST)
        assertEquals(4, c.globalCap)
        assertEquals(1, c.perAssistantCap)
        assertEquals(10_000L, c.slotWaitMs)
        assertEquals(8, c.maxTripsCeiling)
        assertEquals(300, c.timeoutCeilingSec)
    }

    @Test
    fun `caps are monotonically non-decreasing from ASSIST to UNLEASHED`() {
        val order = listOf(
            SubAgentDispatchProfile.ASSIST,
            SubAgentDispatchProfile.NORMAL,
            SubAgentDispatchProfile.BURST,
            SubAgentDispatchProfile.UNLEASHED,
        )
        for (i in 0 until order.size - 1) {
            val a = SubAgentDispatchProfileRules.caps(order[i])
            val b = SubAgentDispatchProfileRules.caps(order[i + 1])
            assertTrue("globalCap ${order[i]} < ${order[i + 1]}", a.globalCap <= b.globalCap)
            assertTrue("perAssistantCap ${order[i]} < ${order[i + 1]}", a.perAssistantCap <= b.perAssistantCap)
        }
    }

    @Test
    fun `effectivePerAssistantCap returns 0 for NEVER`() {
        assertEquals(0, SubAgentDispatchProfileRules.effectivePerAssistantCap(SubAgentDispatchProfile.NEVER, 5))
    }

    @Test
    fun `applyOverrides replaces values and lifts the profile preset`() {
        // A manual override replaces the profile-clamped value ...
        val (trips, timeout) = SubAgentDispatchProfileRules.applyOverrides(8, 300, 25, 1200)
        assertEquals(25, trips)
        assertEquals(1200, timeout)
        // ... null keeps the profile-clamped value ...
        val (t2, to2) = SubAgentDispatchProfileRules.applyOverrides(8, 300, null, null)
        assertEquals(8, t2)
        assertEquals(300, to2)
        // ... and the engine-wide bounds still bound the manual number.
        val (t3, to3) = SubAgentDispatchProfileRules.applyOverrides(8, 300, 999, 99_999)
        assertEquals(999, t3)
        assertEquals(99_999, to3)
        // A manual number below the request stays a floor (dispatches never get shortened).
        val (t4, to4) = SubAgentDispatchProfileRules.applyOverrides(20, 900, 10, 60)
        assertEquals(20, t4)
        assertEquals(900, to4)
        // 0 = unlimited wins outright, lifting even the profile preset.
        val (t5, to5) = SubAgentDispatchProfileRules.applyOverrides(8, 300, 0, 0)
        assertEquals(0, t5)
        assertEquals(0, to5)
        // 0 coexisting with a null override: null keeps the profile value.
        val (t6, to6) = SubAgentDispatchProfileRules.applyOverrides(8, 300, null, 0)
        assertEquals(8, t6)
        assertEquals(0, to6)
    }

    @Test
    fun `effectivePerAssistantCap is the assistant's own setting`() {
        // The owner's per-assistant number is authoritative; the profile no longer min()'s it down.
        // NORMAL cap=3, assistant=5 → 5
        assertEquals(5, SubAgentDispatchProfileRules.effectivePerAssistantCap(SubAgentDispatchProfile.NORMAL, 5))
        // NORMAL cap=3, assistant=2 → 2
        assertEquals(2, SubAgentDispatchProfileRules.effectivePerAssistantCap(SubAgentDispatchProfile.NORMAL, 2))
        // BURST cap=8, assistant=16 → 16
        assertEquals(16, SubAgentDispatchProfileRules.effectivePerAssistantCap(SubAgentDispatchProfile.BURST, 16))
        // 0 = unlimited passes through untouched
        assertEquals(0, SubAgentDispatchProfileRules.effectivePerAssistantCap(SubAgentDispatchProfile.NORMAL, 0))
    }

    @Test
    fun `clampMaxTrips respects ceiling`() {
        assertEquals(8, SubAgentDispatchProfileRules.clampMaxTrips(SubAgentDispatchProfile.ASSIST, 100))
        assertEquals(30, SubAgentDispatchProfileRules.clampMaxTrips(SubAgentDispatchProfile.NORMAL, 100))
        assertEquals(100, SubAgentDispatchProfileRules.clampMaxTrips(SubAgentDispatchProfile.UNLEASHED, 100))
        assertEquals(5, SubAgentDispatchProfileRules.clampMaxTrips(SubAgentDispatchProfile.NORMAL, 5))
        // 0 = unlimited passes through every ceiling untouched.
        SubAgentDispatchProfile.entries.forEach {
            assertEquals(0, SubAgentDispatchProfileRules.clampMaxTrips(it, 0))
        }
    }

    @Test
    fun `clampTimeout respects ceiling`() {
        assertEquals(300, SubAgentDispatchProfileRules.clampTimeout(SubAgentDispatchProfile.ASSIST, 9999))
        assertEquals(1800, SubAgentDispatchProfileRules.clampTimeout(SubAgentDispatchProfile.NORMAL, 9999))
        assertEquals(9999, SubAgentDispatchProfileRules.clampTimeout(SubAgentDispatchProfile.UNLEASHED, 9999))
        assertEquals(100, SubAgentDispatchProfileRules.clampTimeout(SubAgentDispatchProfile.NORMAL, 100))
        // 0 = unlimited passes through every ceiling untouched.
        SubAgentDispatchProfile.entries.forEach {
            assertEquals(0, SubAgentDispatchProfileRules.clampTimeout(it, 0))
        }
    }
}
