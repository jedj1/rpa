package me.rerere.rikkahub.data.petsprite

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import coil3.request.allowHardware
import coil3.size.Size
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.runBlocking

/**
 * Android glue for the pixel pet: bitmap decoding and lossless PNG rendering.
 * The drawing here mirrors PetSpriteView's Compose canvas (no antialiasing,
 * bottom-anchored, flipped around the sprite center when [flipX]).
 */

/**
 * True when [src] points at an image this app can decode: a `content://` uri, a
 * `file://` uri, or a bare absolute path that exists. Chat attachments are stored as
 * `file://` uris by FilesManager, so a plain `startsWith("/")` test misses every one of them.
 */
fun isReadableImageSource(src: String): Boolean = when {
    src.startsWith("content://") -> true
    src.startsWith("file://") -> File(src.removePrefix("file://")).exists()
    src.startsWith("/") -> File(src).exists()
    else -> false
}

/** Decode an image file/content uri downsampled to <=[maxDim] and extract ARGB pixels. */
fun decodeImageToRgba(context: android.content.Context, src: String, maxDim: Int = 320): Triple<IntArray, Int, Int>? = runCatching {
    // Only content:// goes through the resolver; everything else (including file:// uris
    // written by FilesManager) must be handed to BitmapFactory as a plain filesystem path.
    val src = if (src.startsWith("file://")) src.removePrefix("file://") else src
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    if (src.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(src))?.use { BitmapFactory.decodeStream(it, null, bounds) }
    } else {
        BitmapFactory.decodeFile(src, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        // BitmapFactory can't rasterize SVGs (bounds decode comes back empty). Fall back to
        // the Coil loader — coil-svg's SvgDecoder is already on the classpath.
        return decodeViaCoil(context, src, maxDim)
    }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = if (src.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(src))?.use { BitmapFactory.decodeStream(it, null, opts) }
    } else {
        BitmapFactory.decodeFile(src, opts)
    } ?: return null
    val safe = if (bitmap.config != Bitmap.Config.ARGB_8888) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        bitmap.recycle()
        copy
    } else bitmap
    val w = safe.width
    val h = safe.height
    val pixels = IntArray(w * h)
    safe.getPixels(pixels, 0, w, 0, 0, w, h)
    safe.recycle()
    Triple(pixels, w, h)
}.getOrNull()

/** Render one frame of [sprite] to a square PNG (default 512x512) for previews. */
fun renderPetSpriteToPng(sprite: PetSprite, size: Int = 512, frame: String = "idle"): ByteArray? = runCatching {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawPetSprite(canvas, sprite, frame, size.toFloat(), flipX = false)
    val out = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    out.toByteArray()
}.getOrNull()

/** Paint a pet frame onto an android Canvas (bottom-anchored, integer rects, no AA). */
fun drawPetSprite(canvas: Canvas, sprite: PetSprite, frame: String, size: Float, flipX: Boolean) {
    val grid = sprite.frameOf(frame)
    if (grid.isEmpty()) return
    val rows = grid.size
    val cols = sprite.colsOf(grid)
    if (cols == 0) return

    val dim = max(rows, cols).toFloat()
    val px = size / dim
    val drawW = cols * px
    val drawH = rows * px
    val offsetX = (size - drawW) / 2f
    val offsetY = size - drawH

    canvas.save()
    if (flipX) {
        canvas.translate(offsetX + drawW, offsetY)
        canvas.scale(-1f, 1f)
    } else {
        canvas.translate(offsetX, offsetY)
    }
    val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = false
    }
    for (r in 0 until rows) {
        val row = grid[r]
        for (c in 0 until minOf(row.length, cols)) {
            val color = sprite.palette[row[c].toString()] ?: continue
            paint.color = color.toInt()
            canvas.drawRect(
                RectF(
                    (c * px).toFloat(),
                    (r * px).toFloat(),
                    ((c + 1) * px),
                    ((r + 1) * px),
                ),
                paint,
            )
        }
    }
    canvas.restore()
}

/** BitmapFactory fallback for formats it cannot read (SVG via coil-svg). */
private fun decodeViaCoil(
    context: android.content.Context,
    src: String,
    maxDim: Int,
): Triple<IntArray, Int, Int>? = runCatching {
    val data: Any = if (src.startsWith("content://")) Uri.parse(src) else File(src)
    val request = coil3.request.ImageRequest.Builder(context)
        .data(data)
        .decoderFactory(coil3.svg.SvgDecoder.Factory())
        .allowHardware(false)
        .size(Size(maxDim, maxDim))
        .build()
    val image = runBlocking { coil3.SingletonImageLoader.get(context).execute(request).image }
    val bitmap = (image as? coil3.BitmapImage)?.bitmap ?: return null
    val safe = if (bitmap.config != Bitmap.Config.ARGB_8888) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        bitmap.recycle()
        copy
    } else bitmap
    val w = safe.width
    val h = safe.height
    val pixels = IntArray(w * h)
    safe.getPixels(pixels, 0, w, 0, 0, w, h)
    Triple(pixels, w, h)
}.getOrNull()
