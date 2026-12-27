package me.rerere.rikkahub.ui.components.petsprite

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.petsprite.PetSprite
import me.rerere.rikkahub.data.petsprite.drawPetSprite
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

private enum class PetMode { WALK_LEFT, WALK_RIGHT, IDLE, TAP, DRAG, FALL, CELEBRATE }

/**
 * A pixel desktop pet that patrols along the top edge of the chat input bar —
 * ported 1:1 from Heracles' pixel_pet_overlay.dart (GPL-3.0). Six interactions:
 * walk patrol (2-frame stride), tap (hop + pixel heart), drag (pendulum tilt),
 * fall (gravity + bounce + landing squash), celebrate (repeated hops + pixel
 * stars when a generation finishes). Only the pet's bounding box intercepts
 * touches; the rest of the overlay passes input through.
 */
@Composable
fun PixelPetOverlay(
    sprite: PetSprite,
    modifier: Modifier = Modifier,
    spriteSize: Dp = 64.dp,
    celebrateTick: Int = 0,
    /** How far below the stage bottom the ground line sits (feet embed into the input bar border). */
    groundInset: Dp = 0.dp,
) {
    val density = LocalDensity.current
    val state = remember { PetOverlayState() }
    val sizePx = with(density) { spriteSize.toPx() }
    val walkSpeed = with(density) { 44.dp.toPx() }
    val gravity = with(density) { 1120.dp.toPx() }
    val hopVelocity = with(density) { 260.dp.toPx() }
    val celebrateVelocity = with(density) { 320.dp.toPx() }
    val celebrateGravity = with(density) { 1180.dp.toPx() }
    val edgePad = with(density) { 24.dp.toPx() }
    val hitPad = with(density) { 10.dp.toPx() }
    val insetPx = with(density) { groundInset.toPx() }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    state.tick(
                        dt = ((now - last) / 1_000_000_000.0).coerceIn(0.0, 0.05),
                        sizePx = sizePx,
                        walkSpeed = walkSpeed,
                        gravity = gravity,
                        celebrateGravity = celebrateGravity,
                        edgePad = edgePad,
                        maxX = state.stageMaxX(sizePx, edgePad),
                    )
                }
                last = now
            }
        }
    }

    LaunchedEffect(celebrateTick) {
        if (celebrateTick > 0) state.onCelebrate(celebrateVelocity)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = constraints.maxWidth.toFloat()
        val stageH = constraints.maxHeight.toFloat()
        state.stageW = stageW

        val maxX = max(edgePad, stageW - sizePx - edgePad)
        val maxY = max(0f, stageH + insetPx - sizePx - 8f)
        LaunchedEffect(stageW) { state.initX(maxX, edgePad) }

        // Ground shadow, shrinking as the pet rises.
        val shadowScale = (1f - state.y / 220f).coerceIn(0.35f, 1f)
        val shadowW = sizePx * 0.56f * shadowScale
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset((state.x + (sizePx - shadowW) / 2f).roundToInt(), (2 + insetPx).roundToInt()) }
                .width(with(density) { shadowW.toDp() })
                .height(2.dp)
                .background(LocalContentColor.current.copy(alpha = 0.20f * shadowScale)),
        )

        // Tap heart / celebrate gold stars rising above the head.
        val fxProgress = if (state.fxDuration > 0) (1f - state.fxTimer / state.fxDuration).coerceIn(0f, 1f) else 1f
        if (state.fxTimer > 0) {
            val fxBottom = state.y + sizePx - with(density) { 4.dp.toPx() } +
                fxProgress * with(density) { 20.dp.toPx() }
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset(state.x.roundToInt(), (-fxBottom + insetPx).roundToInt()) }
                    .size(spriteSize, 22.dp),
            ) {
                drawIntoCanvas { canvas ->
                    if (!state.fxIsCelebrate) {
                        drawMiniGrid(canvas.nativeCanvas, PET_HEART, (size.width - 7 * 2f) / 2f, 4f, 2f, Color(0xFFF43F5E))
                    } else {
                        val blink = ((state.animTime * 8).toInt() % 2 == 0)
                        val gold = if (blink) Color(0xFFF59E0B) else Color(0xFFFBBF24)
                        val accent = if (blink) Color(0xFF22C55E) else Color(0xFFF59E0B)
                        drawMiniGrid(canvas.nativeCanvas, PET_STAR, size.width * 0.14f, 6f, 2f, accent)
                        drawMiniGrid(canvas.nativeCanvas, PET_STAR, size.width * 0.44f, 1f, 2.2f, gold)
                        drawMiniGrid(canvas.nativeCanvas, PET_STAR, size.width * 0.74f, 6f, 2f, accent)
                    }
                }
            }
        }

        // The pet itself — the only touch target on the overlay.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset((state.x - hitPad).roundToInt(), (-state.y + insetPx).roundToInt()) }
                .size(
                    with(density) { (sizePx + 2 * hitPad).toDp() },
                    with(density) { (sizePx + hitPad).toDp() },
                )
                .pointerInput(hopVelocity) {
                    detectTapGestures { state.onTap(hopVelocity) }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { state.onDragStart() },
                        onDragEnd = { state.onDragEnd() },
                        onDragCancel = { state.onDragCancel() },
                    ) { change, dragAmount ->
                        change.consume()
                        state.onDrag(
                            dx = dragAmount.x / density.density,
                            dy = dragAmount.y / density.density,
                            dt = 1f,
                            maxX = maxX,
                            maxY = maxY,
                        )
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val frame = state.currentFrame()
            val sx = 1f + state.landSquash * 0.14f
            val sy = 1f - state.landSquash * 0.14f
            Box(
                modifier = Modifier
                    .size(spriteSize)
                    .rotate(state.dragTilt * 180f / Math.PI.toFloat())
                    .scale(scaleX = sx, scaleY = sy),
            ) {
                PetSpriteView(
                    sprite = sprite,
                    frame = frame,
                    size = spriteSize,
                    flipX = state.facingLeft,
                )
            }
        }
    }
}

private val PET_HEART = listOf(
    ".rr.rr.",
    "rrrrrrr",
    "rrrrrrr",
    ".rrrrr.",
    "..rrr..",
    "...r...",
)

private val PET_STAR = listOf(
    "..y..",
    "..y..",
    "yyyyy",
    "..y..",
    "..y..",
)

private fun drawMiniGrid(
    canvas: android.graphics.Canvas,
    grid: List<String>,
    ox: Float,
    oy: Float,
    px: Float,
    color: Color,
) {
    val paint = android.graphics.Paint().apply {
        this.color = color.toArgb()
        isAntiAlias = false
        style = android.graphics.Paint.Style.FILL
    }
    for (r in grid.indices) {
        for (c in 0 until grid[r].length) {
            if (grid[r][c] == '.') continue
            canvas.drawRect(ox + c * px, oy + r * px, ox + (c + 1) * px, oy + (r + 1) * px, paint)
        }
    }
}

private class PetOverlayState {
    var stageW: Float = 0f

    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f) // height above the ground line, always >= 0
    var vy by mutableFloatStateOf(0f)
    var facingLeft by mutableStateOf(false)
    var mode by mutableStateOf(PetMode.WALK_RIGHT)
    var modeTimer by mutableFloatStateOf(2.6f)
    var animTime by mutableFloatStateOf(0f)
    var dragTilt by mutableFloatStateOf(0f)
    var landSquash by mutableFloatStateOf(0f)
    var fxTimer by mutableFloatStateOf(0f)
    var fxDuration by mutableFloatStateOf(0.85f)
    var fxIsCelebrate by mutableStateOf(false)
    private var initializedX = false

    // Estimated drag velocity (dp/s) so a fling tosses the pet upward like Heracles'.
    private var lastDragDy = 0f
    private var lastDragTimeMs = 0L
    private var dragVelocityDy = 0f

    private val rng = Random.Default

    fun stageMaxX(sizePx: Float, edgePad: Float): Float = max(edgePad, stageW - sizePx - edgePad)

    fun initX(maxX: Float, edgePad: Float) {
        if (initializedX) return
        initializedX = true
        x = (stageW * 0.25f).coerceIn(edgePad, maxX)
    }

    fun currentFrame(): String = when (mode) {
        PetMode.DRAG -> "drag"
        PetMode.FALL -> "fall"
        PetMode.TAP -> "tap"
        PetMode.CELEBRATE -> "celebrate"
        PetMode.WALK_LEFT, PetMode.WALK_RIGHT ->
            if ((animTime * 5.5).toInt() % 2 == 0) "walk1" else "walk2"
        PetMode.IDLE -> "idle"
    }

    fun onTap(hopVelocity: Float) {
        if (mode == PetMode.DRAG) return
        mode = PetMode.TAP
        modeTimer = 0.85f
        if (y <= 1f) vy = hopVelocity
        fxIsCelebrate = false
        fxDuration = 0.85f
        fxTimer = 0.85f
    }

    fun onCelebrate(celebrateVelocity: Float) {
        if (mode == PetMode.DRAG) return
        mode = PetMode.CELEBRATE
        modeTimer = 2.6f
        vy = celebrateVelocity
        fxIsCelebrate = true
        fxDuration = 2.6f
        fxTimer = 2.6f
        dragTilt = 0f
    }

    fun onDragStart() {
        mode = PetMode.DRAG
        vy = 0f
        landSquash = 0f
        lastDragTimeMs = 0L
        dragVelocityDy = 0f
        lastDragDy = 0f
    }

    fun onDrag(dx: Float, dy: Float, dt: Float, maxX: Float, maxY: Float) {
        x = (x + dx).coerceIn(24f, maxX)
        y = (y - dy).coerceIn(0f, maxY)
        if (abs(dx) > 0.5f) facingLeft = dx < 0
        dragTilt = (dragTilt * 0.65f + dx * 0.025f).coerceIn(-0.32f, 0.32f)
        // rough upward-velocity estimate from consecutive drag deltas
        val now = System.currentTimeMillis()
        if (lastDragTimeMs > 0) {
            val dtMs = (now - lastDragTimeMs).coerceAtLeast(1)
            val v = -dy / (dtMs / 1000f)
            dragVelocityDy = dragVelocityDy * 0.7f + v * 0.3f
        }
        lastDragTimeMs = now
        lastDragDy = dy
    }

    fun onDragEnd() {
        if (y > 1f) {
            mode = PetMode.FALL
            vy = dragVelocityDy.coerceIn(-200f, 260f)
        } else {
            y = 0f
            vy = 0f
            mode = if (facingLeft) PetMode.WALK_LEFT else PetMode.WALK_RIGHT
            modeTimer = 2.2f
        }
    }

    fun onDragCancel() {
        if (y > 1f) {
            mode = PetMode.FALL
            vy = 0f
        } else {
            y = 0f
            mode = PetMode.IDLE
        }
    }

    fun tick(
        dt: Double,
        sizePx: Float,
        walkSpeed: Float,
        gravity: Float,
        celebrateGravity: Float,
        edgePad: Float,
        maxX: Float,
    ) {
        val d = dt.toFloat()
        animTime += d
        if (landSquash > 0) landSquash = max(0f, landSquash - d * 6.5f)
        if (fxTimer > 0) fxTimer = max(0f, fxTimer - d)
        if (mode != PetMode.DRAG && abs(dragTilt) > 0.002f) {
            dragTilt *= 0.02f.pow(d)
            if (abs(dragTilt) <= 0.002f) dragTilt = 0f
        }
        when (mode) {
            PetMode.DRAG -> dragTilt *= 0.08f.pow(d)

            PetMode.FALL -> {
                vy -= gravity * d
                y += vy * d
                if (y <= 0) {
                    y = 0f
                    if (abs(vy) > 160f) {
                        landSquash = 1f
                        vy = -vy * 0.28f
                    } else {
                        vy = 0f
                        landSquash = 0.65f
                        mode = PetMode.IDLE
                        modeTimer = 0.8f + rng.nextFloat() * 0.7f
                    }
                }
            }

            PetMode.TAP -> {
                modeTimer -= d
                if (y > 0 || vy != 0f) {
                    vy -= gravity * d
                    y += vy * d
                    if (y <= 0) {
                        y = 0f
                        vy = 0f
                        landSquash = 0.6f
                    }
                }
                if (modeTimer <= 0 && y <= 0) {
                    mode = if (rng.nextBoolean()) PetMode.WALK_LEFT else PetMode.WALK_RIGHT
                    facingLeft = mode == PetMode.WALK_LEFT
                    modeTimer = 2f + rng.nextFloat() * 2.4f
                }
            }

            PetMode.CELEBRATE -> {
                modeTimer -= d
                vy -= celebrateGravity * d
                y += vy * d
                if (y <= 0) {
                    y = 0f
                    if (modeTimer > 0.35f) {
                        landSquash = 0.8f
                        vy = 300f
                        facingLeft = !facingLeft
                    } else {
                        vy = 0f
                        landSquash = 0.5f
                        mode = PetMode.IDLE
                        modeTimer = 1f
                    }
                }
            }

            PetMode.WALK_LEFT -> {
                modeTimer -= d
                facingLeft = true
                x -= walkSpeed * d
                if (x <= edgePad) {
                    x = edgePad
                    mode = PetMode.WALK_RIGHT
                    facingLeft = false
                } else if (modeTimer <= 0) {
                    mode = PetMode.IDLE
                    modeTimer = 1.3f + rng.nextFloat() * 1.8f
                }
            }

            PetMode.WALK_RIGHT -> {
                modeTimer -= d
                facingLeft = false
                x += walkSpeed * d
                if (x >= maxX) {
                    x = maxX
                    mode = PetMode.WALK_LEFT
                    facingLeft = true
                } else if (modeTimer <= 0) {
                    mode = PetMode.IDLE
                    modeTimer = 1.3f + rng.nextFloat() * 1.8f
                }
            }

            PetMode.IDLE -> {
                modeTimer -= d
                if (modeTimer <= 0) {
                    mode = if (rng.nextBoolean()) PetMode.WALK_LEFT else PetMode.WALK_RIGHT
                    facingLeft = mode == PetMode.WALK_LEFT
                    modeTimer = 2f + rng.nextFloat() * 2.8f
                }
            }
        }
    }
}
