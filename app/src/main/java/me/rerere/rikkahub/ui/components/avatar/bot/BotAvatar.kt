package me.rerere.rikkahub.ui.components.avatar.bot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.model.BotLook
import me.rerere.rikkahub.data.model.BotTint

/**
 * The living bot avatar (ported from MD3 Agent, huecoder/MD3-Agent GPL-3.0, adapted).
 *
 * While [isWorking] is true (the reply is generating) the body morphs through
 * [BotLook.workingShapes] with a +90° turn per step and the eyes wander; when it settles
 * the body morphs back to the rest shape, snaps to the shape's rotation symmetry and
 * the gaze returns home. Eyes keep blinking on random idle timers. Trimmed from the
 * original: punch, knockout, typing-follow and listening states.
 */
@Composable
fun BotAvatar(
    look: BotLook,
    isWorking: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    lookAt: Offset = Offset.Zero,
) {
    val colors = botTintColors(look.tint)
    val shapes = remember(look.shape, look.workingShapes) { BotMorphs.of(look.shape, look.workingShapes) }
    val motion = remember(shapes) { BotMotion(shapes, startWorking = isWorking) }

    LaunchedEffect(motion, isWorking) { if (isWorking) motion.work() else motion.rest() }
    LaunchedEffect(motion) { motion.blinkForever() }
    LaunchedEffect(motion, lookAt) { motion.lookTo(lookAt, GazeSprings.Home) }

    Canvas(modifier.size(size)) {
        val side = size.minDimension.toFloat()
        rotate(motion.rotation.value) { drawBody(motion, side, colors.container) }
        val (left, right) = BotGeometry.eyes(
            orientation = Orientation.Identity,
            blink = motion.blink.value,
            safeRadius = shapes.safeRadius,
            gaze = BotGeometry.gazeTowards(lookAt.x, lookAt.y),
            wobble = motion.wobble,
        )
        listOfNotNull(left, right).forEach { drawPath(it.toPath(side, center.x, center.y), colors.content) }
    }
}

private fun DrawScope.drawBody(motion: BotMotion, side: Float, color: Color) {
    val path = motion.morph.toPath(motion.progress.value)
    path.transform(Matrix().apply { scale(side, side) })
    drawPath(path, color)
}

// --- tint colors: adapted from MD3 ChatTint.boldColors (fixed light/deep pairs) ---

/** Body + eye colors for a character tint; composable because THEME follows the color scheme. */
data class BotTintColors(val container: Color, val content: Color)

/** Body color of a tint — used by the pickers for swatches. */
@Composable
fun botTintPreview(tint: BotTint): Color {
    val colors = botTintColors(tint)
    return colors.container
}

@Composable
private fun botTintColors(tint: BotTint): BotTintColors =
    if (tint == BotTint.THEME) {
        BotTintColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
    } else {
        val (light, deep) = botTintPalette(tint)
        if (isSystemInDarkTheme()) BotTintColors(light, deep) else BotTintColors(deep, light)
    }

private fun botTintPalette(tint: BotTint): Pair<Color, Color> = when (tint) {
    BotTint.THEME, BotTint.BLUE -> Color(0xFFD8E2FF) to Color(0xFF2A4678)
    BotTint.RED -> Color(0xFFFFDAD6) to Color(0xFF73332E)
    BotTint.ORANGE -> Color(0xFFFFDBCA) to Color(0xFF723611)
    BotTint.AMBER -> Color(0xFFFFDF9E) to Color(0xFF5B4300)
    BotTint.GREEN -> Color(0xFFBCF0B4) to Color(0xFF235024)
    BotTint.TEAL -> Color(0xFFA0F2EA) to Color(0xFF005049)
    BotTint.CYAN -> Color(0xFFBEE9FF) to Color(0xFF004D66)
    BotTint.INDIGO -> Color(0xFFE0E0FF) to Color(0xFF3B4279)
    BotTint.PURPLE -> Color(0xFFF0DBFF) to Color(0xFF5A3D71)
    BotTint.PINK -> Color(0xFFFFD8E8) to Color(0xFF703354)
    BotTint.GRAY -> Color(0xFFE1E2EC) to Color(0xFF44474F)
}
