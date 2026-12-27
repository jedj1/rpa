package me.rerere.rikkahub.ui.components.avatar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.datastore.AgentAvatarSettings
import me.rerere.rikkahub.data.datastore.AvatarCharacter
import me.rerere.rikkahub.data.datastore.AvatarExpression
import me.rerere.rikkahub.data.datastore.AvatarEyeStyle
import me.rerere.rikkahub.data.datastore.AvatarLook
import me.rerere.rikkahub.data.datastore.AvatarSizeQualifier
import kotlin.random.Random

private val EYE_DARK = Color(0xFF20202A)
private val EYE_LIGHT = Color(0xFFF5F5FA)

/** Fraction of the viewport the body occupies, by the user's Size setting. */
private fun bodyFraction(size: AvatarSizeQualifier): Float = when (size) {
    AvatarSizeQualifier.SMALL -> 0.74f
    AvatarSizeQualifier.MEDIUM -> 0.84f
    AvatarSizeQualifier.LARGE -> 0.92f
}

private fun eyeRadiusFraction(size: AvatarSizeQualifier): Float = when (size) {
    AvatarSizeQualifier.SMALL -> 0.10f
    AvatarSizeQualifier.MEDIUM -> 0.14f
    AvatarSizeQualifier.LARGE -> 0.185f
}

/**
 * Draws the configured avatar character inside a square [sidePx] × [sidePx] viewport. Pure
 * canvas - no assets - so the same routine serves the voice overlay, previews and widgets.
 * [blink] is 1f (open) .. 0f (closed); [expression] reshapes eyes and adds a mouth.
 */
fun DrawScope.drawAgentAvatarBody(
    sidePx: Float,
    config: AgentAvatarSettings,
    expression: AvatarExpression,
    blink: Float,
) {
    val s = sidePx
    val c = Offset(s / 2f, s / 2f)
    val bodyR = s * bodyFraction(config.size) / 2f
    val eyeR = bodyR * eyeRadiusFraction(config.eyeSize)
    val eyeGap = bodyR * 0.42f
    // THINKING looks upward, SLEEPY keeps lids mostly closed regardless of blink.
    val effBlink = when (expression) {
        AvatarExpression.SLEEPY -> blink.coerceAtMost(0.18f)
        else -> blink
    }
    val eyeDy = if (expression == AvatarExpression.THINKING) -bodyR * 0.12f else 0f
    val eyeColor = when (config.character) {
        AvatarCharacter.DOT, AvatarCharacter.BIT -> EYE_LIGHT
        else -> if (config.look == AvatarLook.PEARL && config.character == AvatarCharacter.ORB) EYE_DARK else EYE_LIGHT
    }
    val showFace = when (config.character) {
        AvatarCharacter.ORB, AvatarCharacter.DOT -> true
        else -> true
    }

    when (config.character) {
        AvatarCharacter.ORB -> drawOrbBody(s, c, bodyR, config.look)
        AvatarCharacter.DOT -> drawDotBody(c, bodyR)
        AvatarCharacter.BLOB -> drawBlobBody(c, bodyR)
        AvatarCharacter.BIT -> drawBitBody(s, c, bodyR)
        AvatarCharacter.SPROUT -> drawSproutBody(c, bodyR)
        AvatarCharacter.MOON -> drawMoonBody(c, bodyR)
        AvatarCharacter.CLOUD -> drawCloudBody(c, bodyR)
        AvatarCharacter.CAT -> drawCatBody(c, bodyR)
    }

    if (!showFace) return
    // Eyes, offset around the center line.
    val eyeY = c.y + bodyR * 0.05f + eyeDy
    for (dx in listOf(-eyeGap, eyeGap)) {
        drawOneEye(
            center = Offset(c.x + dx, eyeY),
            radius = eyeR,
            style = config.eyes,
            blink = effBlink,
            color = eyeColor,
        )
    }
    // Mouth + extra face furniture per expression.
    val mouthY = eyeY + bodyR * 0.28f
    when (expression) {
        AvatarExpression.HAPPY, AvatarExpression.LOVE -> drawArc(
            color = eyeColor,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(c.x - bodyR * 0.22f, mouthY - bodyR * 0.12f),
            size = Size(bodyR * 0.44f, bodyR * 0.30f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = bodyR * 0.055f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
        )
        AvatarExpression.ALERT -> drawCircle(
            color = eyeColor,
            radius = bodyR * 0.07f,
            center = Offset(c.x, mouthY),
        )
        else -> Unit
    }
    // Blush for the soft characters when happy/in love.
    if (config.character in listOf(
            AvatarCharacter.BLOB, AvatarCharacter.CAT, AvatarCharacter.MOON, AvatarCharacter.CLOUD
        ) && expression in listOf(AvatarExpression.HAPPY, AvatarExpression.LOVE)
    ) {
        val blush = Color(0xFFF0A3A8).copy(alpha = 0.55f)
        for (dx in listOf(-1f, 1f)) {
            drawOvalRect(
                color = blush,
                center = Offset(c.x + dx * bodyR * 0.52f, eyeY + bodyR * 0.16f),
                w = bodyR * 0.22f,
                h = bodyR * 0.13f,
            )
        }
    }
    // Thinking dots floating off the top-right corner.
    if (expression == AvatarExpression.THINKING) {
        val dot = eyeColor.copy(alpha = 0.85f)
        drawCircle(dot, s * 0.028f, Offset(s * 0.80f, s * 0.16f))
        drawCircle(dot, s * 0.040f, Offset(s * 0.88f, s * 0.09f))
        drawCircle(dot, s * 0.052f, Offset(s * 0.95f, s * 0.025f))
    }
}

private fun DrawScope.drawOneEye(
    center: Offset,
    radius: Float,
    style: AvatarEyeStyle,
    blink: Float,
    color: Color,
) {
    val h = radius * blink.coerceIn(0.06f, 1f)
    when (style) {
        AvatarEyeStyle.ROUND -> drawCircle(color, radius, center)
        AvatarEyeStyle.ROUNDED -> drawRoundRect(
            color = color,
            topLeft = Offset(center.x - radius, center.y - h),
            size = Size(radius * 2f, h * 2f),
            cornerRadius = CornerRadius(radius * 0.65f),
        )
        AvatarEyeStyle.SQUARE -> drawRoundRect(
            color = color,
            topLeft = Offset(center.x - radius, center.y - h),
            size = Size(radius * 2f, h * 2f),
            cornerRadius = CornerRadius(radius * 0.10f),
        )
    }
}

private fun DrawScope.drawOvalRect(color: Color, center: Offset, w: Float, h: Float) {
    drawOval(
        color = color,
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
    )
}

/** Body palettes: sphere family follows Look; the other characters keep their own palette. */
private data class Palette(val base: Color, val shade: Color, val eyeFallback: Color)

private fun orbPalette(look: AvatarLook): Palette = when (look) {
    AvatarLook.PEARL -> Palette(Color(0xFFF2F2F4), Color(0xFFB9B9C6), EYE_DARK)
    AvatarLook.OBSIDIAN -> Palette(Color(0xFF23232B), Color(0xFF0D0D12), EYE_LIGHT)
    AvatarLook.GALAXY -> Palette(Color(0xFF3A2E6E), Color(0xFF12101F), EYE_LIGHT)
}

private fun DrawScope.drawOrbBody(s: Float, c: Offset, r: Float, look: AvatarLook) {
    val p = orbPalette(look)
    if (look == AvatarLook.GALAXY) {
        drawCircle(
            brush = Brush.radialGradient(listOf(p.base, p.shade), c, r),
            radius = r,
            center = c,
        )
        // Deterministic speckle field.
        val rnd = Random(7)
        repeat(16) {
            val a = rnd.nextFloat() * 2f * Math.PI.toFloat()
            val d = rnd.nextFloat() * r * 0.92f
            drawCircle(
                Color.White.copy(alpha = 0.25f + rnd.nextFloat() * 0.5f),
                s * 0.006f * (0.5f + rnd.nextFloat()),
                Offset(c.x + d * kotlin.math.cos(a), c.y + d * kotlin.math.sin(a)),
            )
        }
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(p.base, p.base, p.shade),
                center = Offset(c.x - r * 0.25f, c.y - r * 0.3f),
                radius = r * 1.7f,
            ),
            radius = r,
            center = c,
        )
    }
    // Specular highlight.
    drawCircle(
        Color.White.copy(alpha = if (look == AvatarLook.OBSIDIAN) 0.16f else 0.42f),
        r * 0.16f,
        Offset(c.x - r * 0.38f, c.y - r * 0.44f),
    )
}

private fun DrawScope.drawDotBody(c: Offset, r: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFF5C86FF), Color(0xFF2E56E0)),
            center = Offset(c.x - r * 0.3f, c.y - r * 0.35f),
            radius = r * 1.8f,
        ),
        radius = r,
        center = c,
    )
    drawOvalRect(Color.White.copy(alpha = 0.4f), Offset(c.x - r * 0.34f, c.y - r * 0.42f), r * 0.5f, r * 0.3f)
}

private fun DrawScope.drawBlobBody(c: Offset, r: Float) {
    drawOval(
        brush = Brush.radialGradient(
            listOf(Color(0xFFD3E8C9), Color(0xFFA8CCA0)),
            center = Offset(c.x - r * 0.25f, c.y - r * 0.4f),
            radius = r * 1.8f,
        ),
        topLeft = Offset(c.x - r, c.y - r * 0.94f),
        size = Size(r * 2f, r * 1.88f),
    )
}

private fun DrawScope.drawBitBody(s: Float, c: Offset, r: Float) {
    // Pixel robot: dark rounded panel + green CRT head.
    val body = Color(0xFF151B0C)
    val green = Color(0xFF7CE84F)
    drawRoundRect(
        color = body,
        topLeft = Offset(c.x - r, c.y - r),
        size = Size(r * 2f, r * 2f),
        cornerRadius = CornerRadius(r * 0.18f),
    )
    // Antenna.
    drawLine(green, Offset(c.x, c.y - r * 0.55f), Offset(c.x, c.y - r * 0.85f), s * 0.02f)
    drawCircle(green, s * 0.030f, Offset(c.x, c.y - r * 0.92f))
    // Head panel.
    drawRoundRect(
        color = green,
        topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.5f),
        size = Size(r * 1.24f, r * 0.95f),
        cornerRadius = CornerRadius(r * 0.10f),
    )
    // Pixel eyes + mouth.
    val px = Color(0xFF0E1406)
    drawRoundRect(px, Offset(c.x - r * 0.38f, c.y - r * 0.28f), Size(r * 0.20f, r * 0.28f), CornerRadius(2f))
    drawRoundRect(px, Offset(c.x + r * 0.18f, c.y - r * 0.28f), Size(r * 0.20f, r * 0.28f), CornerRadius(2f))
    drawRoundRect(px, Offset(c.x - r * 0.30f, c.y + r * 0.12f), Size(r * 0.60f, r * 0.10f), CornerRadius(2f))
}

private fun DrawScope.drawSproutBody(c: Offset, r: Float) {
    drawBlobBody(c, r)
    // Stem + leaf on top.
    val stem = Color(0xFF7FA86B)
    drawLine(stem, Offset(c.x, c.y - r * 0.86f), Offset(c.x, c.y - r * 1.06f), r * 0.05f)
    rotate(degrees = -32f, pivot = Offset(c.x, c.y - r * 1.04f)) {
        drawOval(
            color = Color(0xFF9CCB84),
            topLeft = Offset(c.x, c.y - r * 1.18f),
            size = Size(r * 0.42f, r * 0.22f),
        )
    }
}

private fun DrawScope.drawMoonBody(c: Offset, r: Float) {
    val moon = Path().apply { addOval(Rect(Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f))) }
    val bite = Path().apply {
        addOval(Rect(Offset(c.x - r * 0.15f, c.y - r * 1.05f), Size(r * 1.7f, r * 1.7f)))
    }
    val crescent = Path.combine(PathOperation.Difference, moon, bite)
    drawPath(crescent, Color(0xFFF6C64A))
}

private fun DrawScope.drawCloudBody(c: Offset, r: Float) {
    val cloud = Color(0xFFE9EFF9)
    drawCircle(cloud, r * 0.55f, Offset(c.x - r * 0.5f, c.y + r * 0.12f))
    drawCircle(cloud, r * 0.72f, Offset(c.x, c.y - r * 0.12f))
    drawCircle(cloud, r * 0.5f, Offset(c.x + r * 0.52f, c.y + r * 0.15f))
    drawRoundRect(
        color = cloud,
        topLeft = Offset(c.x - r * 0.78f, c.y + r * 0.1f),
        size = Size(r * 1.56f, r * 0.62f),
        cornerRadius = CornerRadius(r * 0.31f),
    )
}

private fun DrawScope.drawCatBody(c: Offset, r: Float) {
    val fur = Color(0xFFF2E4CF)
    // Ears behind the head.
    for (dx in listOf(-1f, 1f)) {
        val ear = Path().apply {
            moveTo(c.x + dx * r * 0.32f, c.y - r * 0.52f)
            lineTo(c.x + dx * r * 0.78f, c.y - r * 1.02f)
            lineTo(c.x + dx * r * 0.82f, c.y - r * 0.28f)
            close()
        }
        drawPath(ear, fur)
        drawPath(
            Path().apply {
                moveTo(c.x + dx * r * 0.44f, c.y - r * 0.56f)
                lineTo(c.x + dx * r * 0.70f, c.y - r * 0.86f)
                lineTo(c.x + dx * r * 0.72f, c.y - r * 0.42f)
                close()
            },
            Color(0xFFF0B9C4),
        )
    }
    drawCircle(fur, r, c)
    // Whiskers.
    val wisk = Color(0xFFB9A583)
    for (dx in listOf(-1f, 1f)) {
        for (dy in listOf(-0.06f, 0.04f)) {
            drawLine(
                wisk,
                Offset(c.x + dx * r * 0.55f, c.y + r * dy),
                Offset(c.x + dx * r * 1.05f, c.y + r * (dy - 0.08f)),
                r * 0.03f,
            )
        }
    }
    drawOvalRect(Color(0xFFE2848F), Offset(c.x, c.y + r * 0.22f), r * 0.14f, r * 0.10f)
}

/**
 * Standalone animated preview (settings screens): breathing + blinking, neutral face.
 */
@Composable
fun AgentAvatarPreview(
    config: AgentAvatarSettings,
    modifier: Modifier = Modifier,
    expression: AvatarExpression = AvatarExpression.NEUTRAL,
) {
    val transition = rememberInfiniteTransition(label = "avatar_preview")
    val pulse by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "avatar_preview_breathe",
    )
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
    val sideDp = when (config.size) {
        AvatarSizeQualifier.SMALL -> 96
        AvatarSizeQualifier.MEDIUM -> 112
        AvatarSizeQualifier.LARGE -> 128
    }
    Canvas(
        modifier = modifier
            .size(sideDp.dp)
            .graphicsLayer { scaleX = pulse; scaleY = pulse },
    ) {
        drawAgentAvatarBody(
            sidePx = size.width,
            config = config,
            expression = expression,
            blink = blink.value,
        )
    }
}
