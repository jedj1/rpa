package me.rerere.rikkahub.subagent

/**
 * The five-level sub-agent dispatch posture the device owner picks in Settings → Sub-agents.
 *
 * Replaces the two static number inputs (per-assistant cap + global cap) with a single semantic
 * selector so the user says "how aggressively should the model delegate" instead of tuning raw
 * concurrency numbers.
 *
 * ★拍板：升级默认 = [NEVER]（绝不）— the safest posture; the user opts *out* of delegation
 * deliberately rather than discovering it was on.
 *
 * - [NEVER]: dispatch is disabled. The `subagent_dispatch` tool is not registered; the engine
 *   refuses any dispatch with `disabled_by_policy`. The model is told (via the policy-injection
 *   layer) to do all work inline.
 * - [ASSIST]: conservative. Low caps, short slot wait, tight max_trips/timeout ceilings.
 *   Description tone discourages delegation ("only when your own context cannot fit the work").
 * - [NORMAL]: the previous default. Caps match the old compiled defaults (global 30, per-assistant 3).
 * - [BURST]: high concurrency. Encourages parallel dispatch in the tool description.
 * - [UNLEASHED]: maximum. Caps at the engine's hard limits, loosest ceilings, aggressive tone.
 */
enum class SubAgentDispatchProfile {
    NEVER,
    ASSIST,
    NORMAL,
    BURST,
    UNLEASHED,
}

/**
 * The concrete limits a [SubAgentDispatchProfile] maps to. Pure data — no Android, no I/O.
 *
 * @property globalCap the all-assistants concurrency ceiling the engine enforces.
 * @property perAssistantCap the per-parent-assistant ceiling.
 * @property slotWaitMs how long an over-cap dispatch queues for a free slot before refusing.
 * @property maxTripsCeiling the upper bound the validator clamps `max_trips` to.
 * @property timeoutCeilingSec the upper bound the validator clamps `timeout_seconds` to.
 * @property descriptionTone which static description template the dispatch tool uses.
 */
data class DispatchCaps(
    val globalCap: Int,
    val perAssistantCap: Int,
    val slotWaitMs: Long,
    val maxTripsCeiling: Int,
    val timeoutCeilingSec: Int,
    val descriptionTone: DescriptionTone,
)

enum class DescriptionTone { NEVER, ASSIST, NORMAL, BURST, UNLEASHED }

/**
 * Pure mapping from a [SubAgentDispatchProfile] to its [DispatchCaps]. Unit-testable on a bare JVM.
 *
 * The [NORMAL] values are the old compiled defaults (global 30 = [SubAgentDefaults.GLOBAL_CONCURRENCY_CAP],
 * per-assistant 3 = [SubAgentDefaults.DEFAULT_MAX_TRIPS]'s sibling, slot wait 30s, trips 30, timeout 1800s)
 * so an install that never changes the profile behaves exactly as before.
 */
object SubAgentDispatchProfileRules {

    /**
     * Process-scoped live profile, set by ChatService before tool construction (non-suspend
     * factory reads this). Mirrors [me.rerere.rikkahub.data.ai.limits.ToolRuntimeLimits] pattern.
     */
    @Volatile private var liveProfile: SubAgentDispatchProfile = SubAgentDispatchProfile.NEVER

    fun setLiveDispatchProfile(p: SubAgentDispatchProfile) { liveProfile = p }
    fun getLiveDispatchProfile(): SubAgentDispatchProfile = liveProfile

    fun caps(profile: SubAgentDispatchProfile): DispatchCaps = when (profile) {
        SubAgentDispatchProfile.NEVER -> DispatchCaps(0, 0, 0, 0, 0, DescriptionTone.NEVER)
        SubAgentDispatchProfile.ASSIST -> DispatchCaps(4, 1, 10_000L, 8, 300, DescriptionTone.ASSIST)
        SubAgentDispatchProfile.NORMAL -> DispatchCaps(30, 3, 30_000L, 30, 1800, DescriptionTone.NORMAL)
        SubAgentDispatchProfile.BURST -> DispatchCaps(48, 8, 60_000L, 30, 1800, DescriptionTone.BURST)
        SubAgentDispatchProfile.UNLEASHED -> DispatchCaps(
            globalCap = SubAgentDefaults.MAX_GLOBAL_CONCURRENCY_CAP,
            perAssistantCap = SubAgentDefaults.MAX_PER_ASSISTANT_CAP,
            slotWaitMs = 120_000L,
            maxTripsCeiling = SubAgentDefaults.MAX_MAX_TRIPS,
            timeoutCeilingSec = SubAgentDefaults.MAX_TIMEOUT_SECONDS,
            descriptionTone = DescriptionTone.UNLEASHED,
        )
    }

    /**
     * The effective per-assistant cap. The assistant's own
     * [me.rerere.rikkahub.data.model.Assistant.maxConcurrentSubAgents] field is authoritative:
     * `0` = unlimited, otherwise it is the cap itself (the UI clamps to 1..1_000_000). The
     * profile still gates whether dispatch runs at all plus the global cap / trips / timeout
     * ceilings, but it no longer tightens the per-assistant number the owner explicitly set.
     */
    fun effectivePerAssistantCap(
        profile: SubAgentDispatchProfile,
        assistantCap: Int,
    ): Int {
        val profileCap = caps(profile).perAssistantCap
        if (profileCap == 0) return 0
        return assistantCap
    }

    /** True when the profile allows dispatch at all. */
    fun isDispatchEnabled(profile: SubAgentDispatchProfile): Boolean = profile != SubAgentDispatchProfile.NEVER

    /** Clamp [maxTrips] to the profile's ceiling. */
    fun clampMaxTrips(profile: SubAgentDispatchProfile, maxTrips: Int): Int =
        minOf(maxTrips, caps(profile).maxTripsCeiling)

    /** Clamp [timeoutSeconds] to the profile's ceiling. */
    fun clampTimeout(profile: SubAgentDispatchProfile, timeoutSeconds: Int): Int =
        minOf(timeoutSeconds, caps(profile).timeoutCeilingSec)

    /**
     * Per-profile manual overrides from Settings → Sub-agents ("manual trips/timeout"). `null`
     * means "keep the (already profile-clamped) value"; a positive number RAISES the ceiling —
     * the result is never below the profile-clamped value, so a small manual number cannot
     * shorten a dispatch. `0` means unlimited and wins outright (the one number that may lower
     * the effective cap, by removing it). Both are bounded by the engine-wide
     * [SubAgentDefaults.MAX_MAX_TRIPS] / [SubAgentDefaults.MAX_TIMEOUT_SECONDS] — that is
     * the whole point of typing the number in: lifting the profile preset.
     */
    fun applyOverrides(
        maxTrips: Int,
        timeoutSeconds: Int,
        maxTripsOverride: Int?,
        timeoutOverride: Int?,
    ): Pair<Int, Int> {
        val trips = when {
            maxTripsOverride == null -> maxTrips
            maxTripsOverride == 0 -> 0 // unlimited wins over any profile preset
            else -> maxOf(maxTrips, maxTripsOverride.coerceIn(1, SubAgentDefaults.MAX_MAX_TRIPS))
        }
        val timeout = when {
            timeoutOverride == null -> timeoutSeconds
            timeoutOverride == 0 -> 0 // unlimited wins over any profile preset
            else -> maxOf(timeoutSeconds, timeoutOverride.coerceIn(1, SubAgentDefaults.MAX_TIMEOUT_SECONDS))
        }
        return trips to timeout
    }
}
