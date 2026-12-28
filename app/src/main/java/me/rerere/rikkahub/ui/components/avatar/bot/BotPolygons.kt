package me.rerere.rikkahub.ui.components.avatar.bot

import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import me.rerere.rikkahub.data.model.BotShape

val BotShape.polygon: RoundedPolygon
    get() = when (this) {
        BotShape.CIRCLE -> MaterialShapes.Circle
        BotShape.HEXAGON -> RoundedHexagon
        BotShape.SQUARE -> MaterialShapes.Square
        BotShape.SLANTED -> MaterialShapes.Slanted
        BotShape.ARCH -> MaterialShapes.Arch
        BotShape.FAN -> MaterialShapes.Fan
        BotShape.ARROW -> MaterialShapes.Arrow
        BotShape.SEMI_CIRCLE -> MaterialShapes.SemiCircle
        BotShape.OVAL -> MaterialShapes.Oval
        BotShape.PILL -> MaterialShapes.Pill
        BotShape.TRIANGLE -> MaterialShapes.Triangle
        BotShape.DIAMOND -> MaterialShapes.Diamond
        BotShape.CLAM_SHELL -> MaterialShapes.ClamShell
        BotShape.PENTAGON -> MaterialShapes.Pentagon
        BotShape.GEM -> MaterialShapes.Gem
        BotShape.SUNNY -> MaterialShapes.Sunny
        BotShape.VERY_SUNNY -> MaterialShapes.VerySunny
        BotShape.COOKIE_4 -> MaterialShapes.Cookie4Sided
        BotShape.COOKIE_6 -> MaterialShapes.Cookie6Sided
        BotShape.COOKIE_7 -> MaterialShapes.Cookie7Sided
        BotShape.COOKIE_9 -> MaterialShapes.Cookie9Sided
        BotShape.COOKIE_12 -> MaterialShapes.Cookie12Sided
        BotShape.GHOSTISH -> MaterialShapes.Ghostish
        BotShape.CLOVER_4 -> MaterialShapes.Clover4Leaf
        BotShape.CLOVER_8 -> MaterialShapes.Clover8Leaf
        BotShape.BURST -> MaterialShapes.Burst
        BotShape.SOFT_BURST -> MaterialShapes.SoftBurst
        BotShape.BOOM -> MaterialShapes.Boom
        BotShape.SOFT_BOOM -> MaterialShapes.SoftBoom
        BotShape.FLOWER -> MaterialShapes.Flower
        BotShape.PUFFY -> MaterialShapes.Puffy
        BotShape.PUFFY_DIAMOND -> MaterialShapes.PuffyDiamond
        BotShape.PIXEL_CIRCLE -> MaterialShapes.PixelCircle
        BotShape.PIXEL_TRIANGLE -> MaterialShapes.PixelTriangle
        BotShape.BUN -> MaterialShapes.Bun
        BotShape.HEART -> MaterialShapes.Heart
    }

val BotShape.symmetryDegrees: Float
    get() = when (this) {
        BotShape.CIRCLE -> 0f
        BotShape.HEXAGON, BotShape.COOKIE_6 -> 60f
        BotShape.SQUARE, BotShape.COOKIE_4, BotShape.CLOVER_4 -> 90f
        BotShape.PENTAGON -> 72f
        BotShape.COOKIE_7 -> FULL_TURN / 7f
        BotShape.COOKIE_9 -> 40f
        BotShape.COOKIE_12, BotShape.BURST, BotShape.SOFT_BURST -> 30f
        BotShape.SUNNY, BotShape.VERY_SUNNY, BotShape.CLOVER_8, BotShape.FLOWER -> 45f
        BotShape.OVAL, BotShape.PILL, BotShape.DIAMOND -> 180f
        else -> FULL_TURN
    }

object BotPolygons {
    private const val FACE_SAFETY = 0.94f
    private const val MIN_FACE_RADIUS = 0.3f

    val faces: List<BotShape> by lazy { BotShape.entries.filter { faceRadius(it) != null } }

    fun faceRadius(shape: BotShape): Float? =
        (BotGeometry.innerRadius(shape.polygon.cubics) * FACE_SAFETY).takeIf { it >= MIN_FACE_RADIUS }
}

private const val FULL_TURN = 360f
private const val HEXAGON_ROUNDING = 0.28f

private val RoundedHexagon: RoundedPolygon by lazy {
    RoundedPolygon(
        numVertices = 6,
        radius = BotGeometry.CENTER,
        centerX = BotGeometry.CENTER,
        centerY = BotGeometry.CENTER,
        rounding = CornerRounding(HEXAGON_ROUNDING),
    ).normalized()
}
