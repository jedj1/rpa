package me.rerere.rikkahub.subagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAgentRequestValidationTest {

    @Test fun `blank task rejected`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = ""))
        assertEquals("invalid_task", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `whitespace-only task rejected`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "   "))
        assertEquals("invalid_task", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `valid request accepted with trimmed task`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "  go research X  "))
        val ok = r as SubAgentRequestValidator.Result.Ok
        assertEquals("go research X", ok.request.task)
    }

    @Test fun `negative timeout rejected`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", timeoutSeconds = -1))
        assertEquals("invalid_timeout", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `zero timeout accepted as unlimited`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", timeoutSeconds = 0))
        assertTrue(r is SubAgentRequestValidator.Result.Ok)
    }

    @Test fun `timeout above max rejected`() {
        val r = SubAgentRequestValidator.validate(
            SubAgentRequest(task = "x", timeoutSeconds = SubAgentDefaults.MAX_TIMEOUT_SECONDS + 1)
        )
        assertEquals("invalid_timeout", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `negative max trips rejected`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", maxTrips = -1))
        assertEquals("invalid_max_trips", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `zero max trips accepted as unlimited`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", maxTrips = 0))
        assertTrue(r is SubAgentRequestValidator.Result.Ok)
    }

    @Test fun `max trips above ceiling rejected`() {
        val r = SubAgentRequestValidator.validate(
            SubAgentRequest(task = "x", maxTrips = SubAgentDefaults.MAX_MAX_TRIPS + 1)
        )
        assertEquals("invalid_max_trips", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `oversize label rejected`() {
        val long = "x".repeat(SubAgentDefaults.MAX_LABEL_LENGTH + 1)
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", label = long))
        assertEquals("invalid_label", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `no_result defaults to false`() {
        assertEquals(false, SubAgentRequest(task = "x").noResult)
    }

    @Test fun `no_result true is preserved through validation`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", noResult = true))
        val ok = r as SubAgentRequestValidator.Result.Ok
        assertTrue(ok.request.noResult)
    }

    @Test fun `boundary values accepted`() {
        val ok = SubAgentRequestValidator.validate(
            SubAgentRequest(
                task = "x",
                timeoutSeconds = SubAgentDefaults.MAX_TIMEOUT_SECONDS,
                maxTrips = SubAgentDefaults.MAX_MAX_TRIPS,
                label = "x".repeat(SubAgentDefaults.MAX_LABEL_LENGTH),
            )
        )
        assertTrue(ok is SubAgentRequestValidator.Result.Ok)
    }

    @Test fun `reasoning_level defaults to null`() {
        assertEquals(null, SubAgentRequest(task = "x").reasoningLevel)
    }

    @Test fun `every valid reasoning_level is accepted`() {
        for (level in SubAgentDefaults.VALID_REASONING_LEVELS) {
            val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", reasoningLevel = level))
            val ok = r as SubAgentRequestValidator.Result.Ok
            assertEquals(level, ok.request.reasoningLevel)
        }
    }

    @Test fun `an unknown reasoning_level is rejected, not coerced`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", reasoningLevel = "ultra"))
        val reject = r as SubAgentRequestValidator.Result.Reject
        assertEquals("invalid_reasoning_level", reject.error)
        assertTrue(reject.detail.contains("ultra"))
    }

    @Test fun `reasoning_level exposes the canonical ladder and keeps the legacy alias`() {
        assertEquals(
            listOf("off", "default", "low", "medium", "high", "xhigh", "max"),
            SubAgentDefaults.VALID_REASONING_LEVELS,
        )
        assertTrue(SubAgentRequestValidator.validate(
            SubAgentRequest(task = "x", reasoningLevel = "auto")
        ) is SubAgentRequestValidator.Result.Ok)
    }

    @Test fun `retry_on_failure defaults to DEFAULT_RETRY_ON_FAILURE`() {
        assertEquals(
            SubAgentDefaults.DEFAULT_RETRY_ON_FAILURE,
            SubAgentRequest(task = "x").retryOnFailure,
        )
    }

    @Test fun `retry_on_failure below 0 rejected`() {
        val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", retryOnFailure = -1))
        assertEquals("invalid_retry_on_failure", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `retry_on_failure above max rejected`() {
        val r = SubAgentRequestValidator.validate(
            SubAgentRequest(task = "x", retryOnFailure = SubAgentDefaults.MAX_RETRY_ON_FAILURE + 1)
        )
        assertEquals("invalid_retry_on_failure", (r as SubAgentRequestValidator.Result.Reject).error)
    }

    @Test fun `retry_on_failure boundary values accepted`() {
        for (v in listOf(0, SubAgentDefaults.MAX_RETRY_ON_FAILURE)) {
            val r = SubAgentRequestValidator.validate(SubAgentRequest(task = "x", retryOnFailure = v))
            val ok = r as SubAgentRequestValidator.Result.Ok
            assertEquals(v, ok.request.retryOnFailure)
        }
    }
}
