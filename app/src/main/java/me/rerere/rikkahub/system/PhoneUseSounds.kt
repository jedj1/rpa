package me.rerere.rikkahub.system

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.TapSound

/**
 * Tap sounds for the phone-use cursor (ported from MD3-Agent's PhoneUseSounds).
 * A tiny SoundPool playing the bundled tap clips — used by the cursor preview
 * and, in a later pass, by the live cursor overlay when the agent taps.
 */
class PhoneUseSounds(private val appContext: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val loaded = mapOf(
        TapSound.SOFT_A to pool.load(appContext, R.raw.tap_soft_a, 1),
        TapSound.SOFT_B to pool.load(appContext, R.raw.tap_soft_b, 1),
        TapSound.MOUSE to pool.load(appContext, R.raw.click_mouse, 1),
    )

    fun play(sound: TapSound, volume: Float) {
        val id = loaded[sound] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    private companion object {
        const val MAX_STREAMS = 4
    }
}
