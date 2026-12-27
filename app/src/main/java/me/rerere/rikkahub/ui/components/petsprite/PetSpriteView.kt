package me.rerere.rikkahub.ui.components.petsprite

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.petsprite.PetSprite
import me.rerere.rikkahub.data.petsprite.drawPetSprite

/**
 * Static pixel-pet preview: one frame of a [PetSprite] drawn cell-by-cell with
 * antialiasing off, scaled to [size], feet pinned to the bottom edge.
 */
@Composable
fun PetSpriteView(
    sprite: PetSprite,
    modifier: Modifier = Modifier,
    frame: String = "idle",
    size: Dp = 48.dp,
    flipX: Boolean = false,
) {
    Canvas(modifier = modifier.size(size)) {
        drawIntoCanvas { canvas ->
            drawPetSprite(
                canvas = canvas.nativeCanvas,
                sprite = sprite,
                frame = frame,
                size = this.size.width,
                flipX = flipX,
            )
        }
    }
}
