package me.rerere.rikkahub.data.petsprite

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Image -> pixel-pet converter, ported 1:1 from Heracles' pet_pixelizer.dart (GPL-3.0).
 * Pure Kotlin (no Android imports) so it stays JVM-testable.
 *
 * Pipeline:
 *  1) alpha mask; if the source has <5% transparency, strip the background by
 *     sampling a 0..6px border ring for the dominant background color, trimming
 *     screenshot black bars, then BFS flood-filling from all ring seeds
 *  2) drop connected components smaller than 3% of the main blob (watermarks/noise)
 *  3) tight-crop, horizontally centered, feet pinned to the bottom edge
 *  4) downsample to g x g by dominant (mode) color-cluster per cell, keeping a sharp
 *     ink outline for cells that are >=38% dark, lightly boosting saturation otherwise
 *  5) palette = up to 48 distinct colors mapped to chars a-z A-Z 0-9
 *  6) animation frames synthesized from the idle grid
 */
private const val PALETTE_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
private const val MAX_COLORS = 48

fun pixelizeRgbaToPetSprite(
    rgba: IntArray,
    width: Int,
    height: Int,
    id: String,
    name: String,
    gridSize: Int = 32,
): PetSprite? {
    val g = gridSize.coerceIn(24, 40)
    if (width <= 0 || height <= 0 || rgba.size < width * height * 4) return null

    // 1. alpha mask (1 = foreground)
    val total = width * height
    val mask = IntArray(total)
    var transparentCount = 0
    for (i in 0 until total) {
        val a = (rgba[i] ushr 24) and 0xFF
        if (a < 48) {
            transparentCount++
            mask[i] = 0
        } else {
            mask[i] = 1
        }
    }

    // Screenshot-style opaque image: strip the solid background.
    if (transparentCount < total * 0.05) {
        removeBorderBackgroundRobust(rgba, mask, width, height)
    }

    // 2. connected-component filter: kill watermarks / stray dots.
    keepMainComponents(mask, width, height)

    // 3. tight bounding box of the subject.
    var minX = width
    var maxX = -1
    var minY = height
    var maxY = -1
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (mask[y * width + x] == 1) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (maxX < minX || maxY < minY) return null

    val cropW = maxX - minX + 1
    val cropH = maxY - minY + 1
    val side = max(cropW, cropH)
    val padLeft = (side - cropW) / 2.0
    val padTop = (side - cropH).toDouble()

    // 4. mode-cluster sampling into a g x g grid.
    val cells = Array(g) { arrayOfNulls<Int>(g) }
    val globalCounts = HashMap<Int, Int>()

    for (r in 0 until g) {
        val y0 = floor((r * side) / g.toDouble() - padTop).toInt() + minY
        val y1 = ceil(((r + 1) * side) / g.toDouble() - padTop).toInt() + minY
        for (c in 0 until g) {
            val x0 = floor((c * side) / g.toDouble() - padLeft).toInt() + minX
            val x1 = ceil(((c + 1) * side) / g.toDouble() - padLeft).toInt() + minX

            var fgCount = 0
            var sampleCount = 0
            var darkLineCount = 0
            val bucketCounts = HashMap<Int, Int>()
            val bucketSumR = HashMap<Int, Int>()
            val bucketSumG = HashMap<Int, Int>()
            val bucketSumB = HashMap<Int, Int>()

            for (sy in y0 until y1) {
                for (sx in x0 until x1) {
                    sampleCount++
                    if (sx < minX || sx > maxX || sy < minY || sy > maxY) continue
                    val idx = sy * width + sx
                    if (mask[idx] == 0) continue
                    fgCount++
                    val p = rgba[idx]
                    val cr = (p ushr 16) and 0xFF
                    val cg = (p ushr 8) and 0xFF
                    val cb = p and 0xFF
                    val luma = (cr * 299 + cg * 587 + cb * 114) / 1000
                    if (luma < 68) darkLineCount++

                    val key = (quantStep(cr, 20) shl 16) or (quantStep(cg, 20) shl 8) or quantStep(cb, 20)
                    bucketCounts[key] = (bucketCounts[key] ?: 0) + 1
                    bucketSumR[key] = (bucketSumR[key] ?: 0) + cr
                    bucketSumG[key] = (bucketSumG[key] ?: 0) + cg
                    bucketSumB[key] = (bucketSumB[key] ?: 0) + cb
                }
            }

            if (sampleCount == 0 || fgCount == 0) continue
            if (fgCount.toDouble() / sampleCount < 0.36) continue

            var bestKey = bucketCounts.keys.first()
            var bestCnt = -1
            for (e in bucketCounts) {
                if (e.value > bestCnt) {
                    bestCnt = e.value
                    bestKey = e.key
                }
            }

            val rgb: Int = if (darkLineCount.toDouble() / fgCount >= 0.38) {
                0x1E293B // sharp ink outline
            } else {
                val avgR = (bucketSumR[bestKey]!! / bestCnt).coerceIn(0, 255)
                val avgG = (bucketSumG[bestKey]!! / bestCnt).coerceIn(0, 255)
                val avgB = (bucketSumB[bestKey]!! / bestCnt).coerceIn(0, 255)
                boostSaturationAndQuantize(avgR, avgG, avgB)
            }
            cells[r][c] = rgb
            globalCounts[rgb] = (globalCounts[rgb] ?: 0) + 1
        }
    }

    if (globalCounts.isEmpty()) return null

    // 5. up to 48 distinct colors, ordered by pixel count.
    val sortedColors = globalCounts.entries.sortedByDescending { it.value }
    val chosen = ArrayList<Int>(MAX_COLORS)
    for (e in sortedColors) {
        if (chosen.size >= MAX_COLORS) break
        if (chosen.none { rgbDist(it, e.key) < 16.0 }) chosen.add(e.key)
    }
    if (chosen.isEmpty()) chosen.add(sortedColors.first().key)

    val palette = HashMap<String, Long?>()
    palette["."] = null
    val colorToChar = HashMap<Int, String>()
    for (i in chosen.indices) {
        if (i >= PALETTE_CHARS.length) break
        val ch = PALETTE_CHARS[i].toString()
        palette[ch] = 0xFF000000L or chosen[i].toLong()
        colorToChar[chosen[i]] = ch
    }

    fun nearestChar(rgb: Int): String {
        colorToChar[rgb]?.let { return it }
        var bestRgb = chosen.first()
        var bestDist = rgbDist(rgb, bestRgb)
        for (i in 1 until chosen.size) {
            val d = rgbDist(rgb, chosen[i])
            if (d < bestDist) {
                bestDist = d
                bestRgb = chosen[i]
            }
        }
        return colorToChar.getValue(bestRgb)
    }

    val idle = List(g) { r ->
        buildString {
            for (c in 0 until g) {
                val cell = cells[r][c]
                append(if (cell == null) "." else nearestChar(cell))
            }
        }
    }

    // 6. synthesize the action frames from idle.
    val walk1 = synthesizeWalkFrame(idle, liftBody = true, footShift = 1)
    val walk2 = synthesizeWalkFrame(idle, liftBody = false, footShift = -1)
    val tap = shiftUp(idle, 1)
    val drag = shiftUp(idle, 1)
    val fall = shiftUp(idle, 2)
    val celebrate = synthesizeWalkFrame(idle, liftBody = true, footShift = 0)

    return PetSprite(
        id = id,
        name = name,
        palette = palette,
        idle = idle,
        walk1 = walk1,
        walk2 = walk2,
        drag = drag,
        tap = tap,
        fall = fall,
        celebrate = celebrate,
        isCustom = true,
    )
}

/** Light saturation boost (1.12x) + step-12 RGB quantization. */
private fun boostSaturationAndQuantize(r: Int, g: Int, b: Int): Int {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    if (maxC - minC < 14) {
        return (quantStep(r, 12) shl 16) or (quantStep(g, 12) shl 8) or quantStep(b, 12)
    }
    val mid = (maxC + minC) / 2.0
    val boost = 1.12
    val br = (mid + (r - mid) * boost).roundToInt().coerceIn(0, 255)
    val bg = (mid + (g - mid) * boost).roundToInt().coerceIn(0, 255)
    val bb = (mid + (b - mid) * boost).roundToInt().coerceIn(0, 255)
    return (quantStep(br, 12) shl 16) or (quantStep(bg, 12) shl 8) or quantStep(bb, 12)
}

/**
 * Screenshot-black-bar / solid-background removal:
 * dominant color in the 0..6px outer ring (step-16 buckets), trim whole edge rows that
 * are >70% non-background (black bars), then BFS flood fill from every ring seed whose
 * color is within distance 52 of the background — interior enclosed areas survive.
 */
private fun removeBorderBackgroundRobust(rgba: IntArray, mask: IntArray, width: Int, height: Int) {
    fun rgbAt(x: Int, y: Int): Int = rgba[y * width + x] and 0xFFFFFF

    val ringBuckets = HashMap<Int, Int>()
    val ringSumR = HashMap<Int, Int>()
    val ringSumG = HashMap<Int, Int>()
    val ringSumB = HashMap<Int, Int>()

    fun sampleRingPixel(x: Int, y: Int) {
        if (x < 0 || x >= width || y < 0 || y >= height) return
        val p = rgba[y * width + x]
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        val key = (quantStep(r, 16) shl 16) or (quantStep(g, 16) shl 8) or quantStep(b, 16)
        ringBuckets[key] = (ringBuckets[key] ?: 0) + 1
        ringSumR[key] = (ringSumR[key] ?: 0) + r
        ringSumG[key] = (ringSumG[key] ?: 0) + g
        ringSumB[key] = (ringSumB[key] ?: 0) + b
    }

    val maxInset = min(6, min(width, height) / 8)
    for (inset in 0..maxInset) {
        for (x in inset until width - inset step 2) {
            sampleRingPixel(x, inset)
            sampleRingPixel(x, height - 1 - inset)
        }
        for (y in inset until height - inset step 2) {
            sampleRingPixel(inset, y)
            sampleRingPixel(width - 1 - inset, y)
        }
    }

    if (ringBuckets.isEmpty()) return
    var bestKey = ringBuckets.keys.first()
    var bestCnt = -1
    var totalRing = 0
    for (e in ringBuckets) {
        totalRing += e.value
        if (e.value > bestCnt) {
            bestCnt = e.value
            bestKey = e.key
        }
    }
    // Only treat it as a solid background when the ring's dominant color is >=25% of the ring.
    if (bestCnt < totalRing * 0.25) return

    val bgR = (ringSumR[bestKey]!! / bestCnt).coerceIn(0, 255)
    val bgG = (ringSumG[bestKey]!! / bestCnt).coerceIn(0, 255)
    val bgB = (ringSumB[bestKey]!! / bestCnt).coerceIn(0, 255)
    val bgRgb = (bgR shl 16) or (bgG shl 8) or bgB

    // Whole-edge screenshot bars: 0..3 outer rows/cols that are >70% non-background.
    val edgeTrim = min(3, min(width, height) / 20)
    for (y in 0 until edgeTrim) {
        var nonBg = 0
        for (x in 0 until width) if (rgbDist(rgbAt(x, y), bgRgb) > 48.0) nonBg++
        if (nonBg > width * 0.7) for (x in 0 until width) mask[y * width + x] = 0
    }
    for (y in height - edgeTrim until height) {
        var nonBg = 0
        for (x in 0 until width) if (rgbDist(rgbAt(x, y), bgRgb) > 48.0) nonBg++
        if (nonBg > width * 0.7) for (x in 0 until width) mask[y * width + x] = 0
    }

    val visited = IntArray(width * height)
    val queue = ArrayDeque<Int>()

    fun tryEnqueue(x: Int, y: Int) {
        if (x < 0 || x >= width || y < 0 || y >= height) return
        val idx = y * width + x
        if (visited[idx] == 1) return
        visited[idx] = 1
        if (rgbDist(rgbAt(x, y), bgRgb) <= 52.0) {
            mask[idx] = 0
            queue.add(idx)
        }
    }

    for (inset in 0..maxInset) {
        for (x in inset until width - inset) {
            tryEnqueue(x, inset)
            tryEnqueue(x, height - 1 - inset)
        }
        for (y in inset until height - inset) {
            tryEnqueue(inset, y)
            tryEnqueue(width - 1 - inset, y)
        }
    }

    while (queue.isNotEmpty()) {
        val idx = queue.removeFirst()
        val x = idx % width
        val y = idx / width
        if (x > 0) tryEnqueue(x - 1, y)
        if (x + 1 < width) tryEnqueue(x + 1, y)
        if (y > 0) tryEnqueue(x, y - 1)
        if (y + 1 < height) tryEnqueue(x, y + 1)
    }
}

/** Keep only components >= 3% of the biggest one (drops bottom watermarks / specks). */
private fun keepMainComponents(mask: IntArray, width: Int, height: Int) {
    val total = width * height
    val labels = IntArray(total)
    val sizes = ArrayList<Int>()
    sizes.add(0)
    val queue = ArrayDeque<Int>()
    var currentLabel = 0
    var maxCompSize = 0

    for (i in 0 until total) {
        if (mask[i] == 0 || labels[i] != 0) continue
        currentLabel++
        var size = 0
        labels[i] = currentLabel
        queue.add(i)
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            size++
            val x = idx % width
            val y = idx / width
            if (x > 0 && mask[idx - 1] == 1 && labels[idx - 1] == 0) {
                labels[idx - 1] = currentLabel; queue.add(idx - 1)
            }
            if (x + 1 < width && mask[idx + 1] == 1 && labels[idx + 1] == 0) {
                labels[idx + 1] = currentLabel; queue.add(idx + 1)
            }
            if (y > 0 && mask[idx - width] == 1 && labels[idx - width] == 0) {
                labels[idx - width] = currentLabel; queue.add(idx - width)
            }
            if (y + 1 < height && mask[idx + width] == 1 && labels[idx + width] == 0) {
                labels[idx + width] = currentLabel; queue.add(idx + width)
            }
        }
        sizes.add(size)
        if (size > maxCompSize) maxCompSize = size
    }

    if (maxCompSize <= 0) return
    val minKeep = max(4, (maxCompSize * 0.03).roundToInt())
    for (i in 0 until total) {
        val lb = labels[i]
        if (lb > 0 && sizes[lb] < minKeep) mask[i] = 0
    }
}

private fun quantStep(v: Int, step: Int): Int = (((v + step / 2) / step) * step).coerceIn(0, 255)

private fun rgbDist(a: Int, b: Int): Double {
    val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
    val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
    val db = (a and 0xFF) - (b and 0xFF)
    return sqrt((dr * dr + dg * dg + db * db).toDouble())
}

/** Shift the grid up by [dy] rows, filling the freed bottom rows with transparent. */
private fun shiftUp(grid: List<String>, dy: Int): List<String> {
    val g = grid.size
    val emptyRow = ".".repeat(grid.first().length)
    return List(g) { r -> if (r + dy < g) grid[r + dy] else emptyRow }
}

/**
 * Walking/celebrating frame: body lifted 1px (or not), bottom-3 rows of feet shifted
 * horizontally by [footShift] pixels for the stride illusion.
 */
private fun synthesizeWalkFrame(idle: List<String>, liftBody: Boolean, footShift: Int): List<String> {
    val g = idle.size
    val cols = idle.first().length
    val base: MutableList<String> = if (liftBody) shiftUp(idle, 1).toMutableList() else idle.toMutableList()
    val footStart = max(0, g - 3)
    for (r in footStart until g) {
        val row = base[r]
        base[r] = when {
            footShift > 0 -> "." + row.substring(0, cols - 1)
            footShift < 0 -> row.substring(1) + "."
            else -> row
        }
    }
    return base
}
