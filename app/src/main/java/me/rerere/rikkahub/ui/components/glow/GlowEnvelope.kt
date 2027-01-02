package me.rerere.rikkahub.ui.components.glow

import me.rerere.rikkahub.data.datastore.AssistantInvokeSettings

/**
 * The glow's intensity envelope over time: smooth-rise, hold, smooth-fall
 * (ported from MD3-Agent's GlowEnvelope).
 */
data class GlowEnvelope(
    val fadeInSeconds: Float,
    val holdSeconds: Float,
    val fadeOutSeconds: Float,
) {
    val durationSeconds: Float get() = fadeInSeconds + holdSeconds + fadeOutSeconds

    fun at(seconds: Float): Float {
        val rise = smooth(seconds / fadeInSeconds)
        val fall = 1f - smooth((seconds - fadeInSeconds - holdSeconds) / fadeOutSeconds)
        return rise * fall
    }

    private fun smooth(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        private const val RISE_SHARE = 0.25f
        private const val FALL_SHARE = 0.3f
        private const val SWEEP_RISE_SECONDS = 0.2f
        private const val SWEEP_FALL_SECONDS = 0.3f

        fun sweeping(totalSeconds: Float): GlowEnvelope {
            val total = totalSeconds.coerceAtLeast(AssistantInvokeSettings.MIN_GLOW_SECONDS)
            return GlowEnvelope(SWEEP_RISE_SECONDS, total - SWEEP_RISE_SECONDS - SWEEP_FALL_SECONDS, SWEEP_FALL_SECONDS)
        }

        fun spanning(totalSeconds: Float): GlowEnvelope {
            val total = totalSeconds.coerceIn(AssistantInvokeSettings.MIN_GLOW_SECONDS, AssistantInvokeSettings.MAX_GLOW_SECONDS)
            return GlowEnvelope(
                fadeInSeconds = total * RISE_SHARE,
                holdSeconds = total * (1f - RISE_SHARE - FALL_SHARE),
                fadeOutSeconds = total * FALL_SHARE,
            )
        }
    }
}
