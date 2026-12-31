package me.rerere.rikkahub.ui.components.ai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import android.os.Build
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import me.rerere.hugeicons.HugeIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import me.rerere.rikkahub.data.datastore.AgentAvatarSettings
import me.rerere.rikkahub.data.datastore.AvatarExpression
import me.rerere.rikkahub.data.datastore.AvatarSizeQualifier
import me.rerere.rikkahub.data.datastore.detectAvatarExpression
import me.rerere.rikkahub.ui.components.avatar.drawAgentAvatarBody
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Mic01
import me.rerere.hugeicons.stroke.Voice
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.pages.chat.VoicePhase
import me.rerere.rikkahub.ui.pages.chat.VoiceSessionState

/**
 * ChatGPT-style full-screen voice conversation: dark scrim, breathing orb with ripple rings,
 * live transcript, the model's reply while it is being spoken, and End + Mute controls.
 */
@Composable
internal fun VoiceConversationOverlay(
    state: VoiceSessionState,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    /** Tap the orb: during Speaking this barges in (stops TTS, re-opens the mic). */
    onOrbTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    speakChunk: Int = 0,
    speakChunks: Int = 0,
    scrimAlpha: Float = 0.94f,
    showRing: Boolean = true,
    avatar: AgentAvatarSettings = AgentAvatarSettings(),
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            // Consume every tap on the scrim: nothing behind the overlay must react while
            // voice mode is up (buttons, text selection, the drawer). Children receive
            // their own touches first, so the orb controls keep working.
            .pointerInput(Unit) { detectTapGestures { } }
            .background(Color.Black.copy(alpha = scrimAlpha.coerceIn(0.3f, 1f))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
        ) {
            // Expression follows the phase; while speaking, reply keywords add flavour.
            val expression = when (state.phase) {
                VoicePhase.Connecting, VoicePhase.Transcribing -> AvatarExpression.THINKING
                VoicePhase.Error -> AvatarExpression.ALERT
                VoicePhase.Speaking -> detectAvatarExpression(state.lastReply.orEmpty()) ?: AvatarExpression.HAPPY
                else -> AvatarExpression.NEUTRAL
            }
            VoiceOrb(
                phase = state.phase,
                muted = state.muted,
                speakChunk = speakChunk,
                speakChunks = speakChunks,
                showRing = showRing,
                avatar = avatar,
                expression = expression,
                onTap = onOrbTap,
                modifier = Modifier.size(180.dp),
            )

            Text(
                text = if (state.muted) stringResource(R.string.chat_page_voice_muted) else phaseLabel(state.phase),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.65f),
            )

            if (state.transcript.isNotBlank()) {
                Text(
                    text = state.transcript,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            val reply = state.lastReply
            if (reply != null && (state.phase == VoicePhase.Speaking || state.phase == VoicePhase.Listening)) {
                Text(
                    text = reply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(36.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Surface(
                    onClick = onToggleMute,
                    shape = CircleShape,
                    color = if (state.muted) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.14f),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                        Icon(
                            imageVector = HugeIcons.Mic01,
                            contentDescription = stringResource(R.string.chat_page_voice_muted),
                            tint = if (state.muted) MaterialTheme.colorScheme.error else Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Surface(
                    onClick = onEnd,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
                        Icon(
                            imageVector = HugeIcons.Cancel01,
                            contentDescription = stringResource(R.string.chat_page_voice_end),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Entry button for the voice conversation. Idle it breathes softly; while a session is live it
 * grows into a colored orb with expanding ripple rings.
 */
@Composable
internal fun VoiceModeButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = me.rerere.rikkahub.ui.theme.LocalUiStyle.current.motionScale > 0f
    val breathe = if (motionEnabled) {
        val transition = rememberInfiniteTransition(label = "voice_mode_button")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.1f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "breathe",
        )
        value
    } else {
        1f
    }
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(36.dp)) {
        if (isActive && motionEnabled) {
            val transition = rememberInfiniteTransition(label = "voice_mode_ripple")
            repeat(2) { ring ->
                val ripple by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(1600, delayMillis = ring * 800, easing = LinearEasing),
                    ),
                    label = "ripple_$ring",
                )
                Box(
                    modifier = Modifier
                        .size(lerp(20.dp, 40.dp, ripple))
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = (1f - ripple) * 0.3f)),
                )
            }
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            tonalElevation = if (isActive) 2.dp else 0.dp,
            color = if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = HugeIcons.Voice,
                    contentDescription = stringResource(R.string.chat_page_voice_title),
                    tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else LocalContentColor.current,
                    modifier = Modifier.size(if (isActive) 18.dp else 18.dp * breathe),
                )
            }
        }
    }
}

@Composable
private fun VoiceOrb(
    phase: VoicePhase,
    muted: Boolean,
    speakChunk: Int,
    speakChunks: Int,
    showRing: Boolean,
    avatar: AgentAvatarSettings,
    expression: AvatarExpression,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Random double-blink so the avatar reads as alive.
    val blink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay((1800..4200).random().toLong())
            blink.animateTo(0.08f, tween(70))
            blink.animateTo(1f, tween(90))
            kotlinx.coroutines.delay(140)
            blink.animateTo(0.08f, tween(70))
            blink.animateTo(1f, tween(90))
        }
    }
    val color = when (phase) {
        VoicePhase.Connecting -> MaterialTheme.colorScheme.outline
        VoicePhase.Transcribing -> MaterialTheme.colorScheme.tertiary
        VoicePhase.Speaking -> MaterialTheme.colorScheme.secondary
        VoicePhase.Error -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    // User-chosen glow wins; otherwise keep the phase tint.
    val glow = avatar.glowArgb?.let { Color(it.toInt()) } ?: color
    // Muted settles the orb: slow breathing, no ripples, dimmed - it reads as "alive but idle".
    val settled = muted || phase == VoicePhase.Connecting
    val active = phase == VoicePhase.Listening || phase == VoicePhase.Speaking
    val breathePeriod = when {
        settled -> 1900
        phase == VoicePhase.Speaking -> 650
        else -> 1100
    }
    val sweepPeriod = if (active) 5200 else 9000
    val dim = if (settled) 0.55f else 1f

    val transition = rememberInfiniteTransition(label = "voice_orb")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(breathePeriod, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "orb_pulse",
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(sweepPeriod, easing = LinearEasing)),
        label = "orb_sweep",
    )
    // Two out-of-phase swells inside the clipped core read as a liquid surface without shaders.
    val swell1 by transition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb_wave_1",
    )
    val swell2 by transition.animateFloat(
        initialValue = 14f,
        targetValue = -14f,
        animationSpec = infiniteRepeatable(tween(2300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb_wave_2",
    )

    Box(
        modifier = modifier
            // Barge-in affordance: tapping the orb while the model speaks interrupts it
            // (Grok/Dots-style speak-over); at other phases the tap is a harmless no-op.
            .then(if (phase == VoicePhase.Speaking) Modifier.clickable(onClick = onTap) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // Speaking progress: a thin ring around the core fills as TTS chunks complete.
        // totalChunks is the REMAINING queue including the current chunk, so the done
        // fraction is chunk / (chunk + remaining).
        val spokenTotal = if (speakChunks > 0) speakChunk + speakChunks else 0
        val ringTarget = if (phase == VoicePhase.Speaking && spokenTotal > 1) {
            (speakChunk.toFloat() / spokenTotal).coerceIn(0f, 1f)
        } else 0f
        val ringFraction by animateFloatAsState(
            targetValue = ringTarget,
            animationSpec = tween(400, easing = FastOutSlowInEasing),
            label = "voice_ring",
        )
        if (showRing && ringFraction > 0f) {
            Canvas(modifier = Modifier.size(150.dp)) {
                drawArc(
                    color = color.copy(alpha = 0.9f),
                    startAngle = -90f,
                    sweepAngle = 360f * ringFraction,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        // Ambient glow: a large blurred halo behind the core lights the scrim around the orb.
        // blur() is API 31+; older devices get stacked translucent discs, the classic glow
        // approximation.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            Box(
                modifier = Modifier
                    .size(210.dp * pulse)
                    .graphicsLayer { alpha = 0.62f * dim }
                    .clip(CircleShape)
                    .background(glow)
                    .blur(52.dp),
            )
        } else {
            repeat(3) { layer ->
                Box(
                    modifier = Modifier
                        .size((150 + layer * 26).dp * pulse)
                        .clip(CircleShape)
                        .background(color.copy(alpha = (0.16f - layer * 0.045f) * dim)),
                )
            }
        }

        // Expanding rings while the conversation is live.
        if (active && !muted) {
            repeat(3) { ring ->
                val ripple by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(2000, delayMillis = ring * 650, easing = LinearEasing),
                    ),
                    label = "orb_ripple_$ring",
                )
                Box(
                    modifier = Modifier
                        .size(lerp(104.dp, 188.dp, ripple))
                        .clip(CircleShape)
                        .background(color.copy(alpha = (1f - ripple) * 0.14f * dim)),
                )
            }
        }

        // Core: the configured assistant character, drawn procedurally (see AgentAvatar.kt).
        val bodySide = when (avatar.size) {
            AvatarSizeQualifier.SMALL -> 100.dp
            AvatarSizeQualifier.MEDIUM -> 118.dp
            AvatarSizeQualifier.LARGE -> 136.dp
        }
        Canvas(
            modifier = Modifier
                .size(bodySide * pulse)
                .graphicsLayer { alpha = dim },
        ) {
            drawAgentAvatarBody(
                sidePx = size.width,
                config = avatar,
                expression = expression,
                blink = blink.value,
            )
        }
    }
}
@Composable
private fun phaseLabel(phase: VoicePhase): String = when (phase) {
    VoicePhase.Off -> ""
    VoicePhase.Connecting -> stringResource(R.string.chat_page_voice_connecting)
    VoicePhase.Listening -> stringResource(R.string.chat_page_voice_listening)
    VoicePhase.Transcribing -> stringResource(R.string.chat_page_voice_transcribing)
    VoicePhase.Speaking -> stringResource(R.string.chat_page_voice_speaking)
    VoicePhase.Error -> stringResource(R.string.chat_page_voice_paused)
}
