package com.xdlands.autopixel

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object DurangoEngine {

    // Exact 60 Durango Palette Colors extracted from AutoPixelStudio.dll
    val FULL_PALETTE = intArrayOf(
        Color.rgb(0, 186, 228),
        Color.rgb(246, 208, 132),
        Color.rgb(205, 218, 139),
        Color.rgb(247, 171, 171),
        Color.rgb(151, 213, 192),
        Color.rgb(80, 109, 220),
        Color.rgb(166, 113, 255),
        Color.rgb(159, 153, 150),
        Color.rgb(184, 66, 77),
        Color.rgb(9, 137, 147),
        Color.rgb(173, 160, 231),
        Color.rgb(236, 124, 98),
        Color.rgb(200, 192, 190),
        Color.rgb(226, 151, 230),
        Color.rgb(172, 203, 41),
        Color.rgb(87, 71, 175),
        Color.rgb(78, 12, 255),
        Color.rgb(120, 133, 255),
        Color.rgb(131, 74, 202),
        Color.rgb(49, 49, 255),
        Color.rgb(214, 244, 255),
        Color.rgb(255, 237, 192),
        Color.rgb(168, 168, 170),
        Color.rgb(255, 205, 205),
        Color.rgb(198, 255, 235),
        Color.rgb(114, 255, 255),
        Color.rgb(145, 58, 255),
        Color.rgb(107, 107, 107),
        Color.rgb(0, 0, 77),
        Color.rgb(122, 66, 255),
        Color.rgb(131, 207, 255),
        Color.rgb(255, 168, 255),
        Color.rgb(194, 195, 197),
        Color.rgb(255, 100, 100),
        Color.rgb(220, 255, 103),
        Color.rgb(255, 39, 166),
        Color.rgb(104, 11, 255),
        Color.rgb(95, 95, 95),
        Color.rgb(122, 52, 73),
        Color.rgb(82, 153, 255),
        Color.rgb(132, 251, 255),
        Color.rgb(255, 227, 156),
        Color.rgb(222, 222, 222),
        Color.rgb(255, 76, 248),
        Color.rgb(255, 255, 255),
        Color.rgb(73, 37, 255),
        Color.rgb(188, 44, 255),
        Color.rgb(48, 48, 48),
        Color.rgb(231, 31, 114),
        Color.rgb(150, 49, 255),
        Color.rgb(212, 211, 255),
        Color.rgb(255, 225, 255),
        Color.rgb(243, 243, 243),
        Color.rgb(255, 167, 250),
        Color.rgb(187, 243, 13),
        Color.rgb(0, 42, 255),
        Color.rgb(239, 11, 255),
        Color.rgb(11, 11, 11),
        Color.rgb(179, 9, 109),
        Color.rgb(47, 199, 255)
    )

    fun getColorCountForLevel(level: Int): Int {
        return when (level) {
            1 -> 20
            2 -> 30
            3 -> 40
            4 -> 50
            else -> 60
        }
    }

    fun findNearestColorIndex(r: Int, g: Int, b: Int, maxColors: Int): Int {
        val limit = min(maxColors, FULL_PALETTE.size)
        var bestIdx = 0
        var bestDist = Long.MAX_VALUE
        for (i in 0 until limit) {
            val c = FULL_PALETTE[i]
            val dr = (r - Color.red(c)).toLong()
            val dg = (g - Color.green(c)).toLong()
            val db = (b - Color.blue(c)).toLong()
            val dist = dr * dr + dg * dg + db * db
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
        return bestIdx
    }

    data class QuantizeResult(
        val previewBitmap: Bitmap,
        val indices: IntArray,
        val size: Int,
        val usedColors: Int
    )

    // Sampling: 0 = Sharp Point, 1 = Dither Diffusion (Floyd-Steinberg Serpentine), 2 = Smooth
    // CropMode: 0 = Center 1:1, 1 = Stretch
    fun quantizeBitmap(
        source: Bitmap,
        targetSize: Int = 32,
        colorLevel: Int = 4,
        samplingMethod: Int = 1,
        ditherAmount: Float = 0.75f,
        cropMode: Int = 0
    ): QuantizeResult {
        val cropped = if (cropMode == 0 && source.width != source.height) {
            val side = min(source.width, source.height)
            val x = (source.width - side) / 2
            val y = (source.height - side) / 2
            Bitmap.createBitmap(source, x, y, side, side)
        } else {
            source
        }

        val filter = (samplingMethod == 2)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, filter)

        val maxColors = getColorCountForLevel(colorLevel)
        val total = targetSize * targetSize
        val indices = IntArray(total)
        val outBmp = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)

        val rBuf = FloatArray(total)
        val gBuf = FloatArray(total)
        val bBuf = FloatArray(total)

        for (y in 0 until targetSize) {
            for (x in 0 until targetSize) {
                val p = scaled.getPixel(x, y)
                val i = y * targetSize + x
                rBuf[i] = Color.red(p).toFloat()
                gBuf[i] = Color.green(p).toFloat()
                bBuf[i] = Color.blue(p).toFloat()
            }
        }

        val usedSet = HashSet<Int>()

        for (y in 0 until targetSize) {
            val leftToRight = (samplingMethod != 1) || (y % 2 == 0)
            val xRange = if (leftToRight) (0 until targetSize) else (targetSize - 1 downTo 0)
            val dir = if (leftToRight) 1 else -1

            for (x in xRange) {
                val i = y * targetSize + x
                val oldR = rBuf[i].coerceIn(0f, 255f).toInt()
                val oldG = gBuf[i].coerceIn(0f, 255f).toInt()
                val oldB = bBuf[i].coerceIn(0f, 255f).toInt()

                val palIdx = findNearestColorIndex(oldR, oldG, oldB, maxColors)
                indices[i] = palIdx
                usedSet.add(palIdx)

                val chosen = FULL_PALETTE[palIdx]
                outBmp.setPixel(x, y, chosen)

                if (samplingMethod == 1 && ditherAmount > 0f) {
                    val errR = (oldR - Color.red(chosen)) * ditherAmount
                    val errG = (oldG - Color.green(chosen)) * ditherAmount
                    val errB = (oldB - Color.blue(chosen)) * ditherAmount

                    fun addErr(nx: Int, ny: Int, weight: Float) {
                        if (nx in 0 until targetSize && ny in 0 until targetSize) {
                            val ni = ny * targetSize + nx
                            rBuf[ni] = (rBuf[ni] + errR * weight).coerceIn(-64f, 320f)
                            gBuf[ni] = (gBuf[ni] + errG * weight).coerceIn(-64f, 320f)
                            bBuf[ni] = (bBuf[ni] + errB * weight).coerceIn(-64f, 320f)
                        }
                    }

                    addErr(x + dir, y, 7f / 16f)
                    addErr(x - dir, y + 1, 3f / 16f)
                    addErr(x, y + 1, 5f / 16f)
                    addErr(x + dir, y + 1, 1f / 16f)
                }
            }
        }

        return QuantizeResult(outBmp, indices, targetSize, usedSet.size)
    }

    // Blueprint Code RLE (XD-Code compatible with Pioneer Notebook)
    fun paletteIndexToToken(index: Int): String {
        val row = index / 10
        val col = index % 10
        val rowChar = ('A'.code + row).toChar()
        val colChar = ('0'.code + col).toChar()
        return "$rowChar$colChar"
    }

    fun tokenToPaletteIndex(token: String): Int {
        if (token.length != 2) return -1
        val row = token[0].uppercaseChar().code - 'A'.code
        val col = token[1].code - '0'.code
        if (row !in 0..5 || col !in 0..9) return -1
        return row * 10 + col
    }

    fun encodeRle(indices: IntArray): String {
        if (indices.isEmpty()) return ""
        val sb = StringBuilder()
        var current = indices[0]
        var count = 1
        for (i in 1 until indices.size) {
            if (indices[i] == current) {
                count++
            } else {
                appendRun(sb, current, count)
                current = indices[i]
                count = 1
            }
        }
        appendRun(sb, current, count)
        return sb.toString()
    }

    private fun appendRun(sb: StringBuilder, palIdx: Int, count: Int) {
        val tok = paletteIndexToToken(palIdx)
        if (count > 1) sb.append("$tok*$count") else sb.append(tok)
    }

    fun decodeRle(code: String): Pair<Int, IntArray>? {
        val clean = code.replace(Regex("\\s+"), "").uppercase()
        if (clean.isEmpty()) return null
        val list = ArrayList<Int>()
        var i = 0
        while (i < clean.length) {
            if (i + 1 >= clean.length) return null
            val tok = clean.substring(i, i + 2)
            val palIdx = tokenToPaletteIndex(tok)
            if (palIdx < 0) return null
            i += 2
            var count = 1
            if (i < clean.length && clean[i] == '*') {
                i++
                val start = i
                while (i < clean.length && clean[i].isDigit()) i++
                if (start == i) return null
                count = clean.substring(start, i).toIntOrNull() ?: return null
            }
            repeat(count) { list.add(palIdx) }
        }
        val size = when (list.size) {
            1024 -> 32
            256 -> 16
            else -> return null
        }
        return Pair(size, list.toIntArray())
    }

    // Hexagon Palette Geometry (matches Durango 3-column staggered hex grid)
    fun getCanvasPixelPos(minX: Float, minY: Float, maxX: Float, maxY: Float, gridSize: Int, px: Int, py: Int): PointF {
        val stepX = (maxX - minX) / gridSize
        val stepY = (maxY - minY) / gridSize
        return PointF(
            minX + (px + 0.5f) * stepX,
            minY + (py + 0.5f) * stepY
        )
    }

    // Returns screen coordinate for color slot (0..19 per page) in the calibrated palette box
    fun getPaletteSlotPos(minX: Float, minY: Float, maxX: Float, maxY: Float, slotInPage: Int): PointF {
        val w = maxX - minX
        val h = maxY - minY
        // Durango palette displays 4 columns x 5 rows staggered hexes (20 colors per page)
        val cols = 4
        val rows = 5
        val col = slotInPage % cols
        val row = slotInPage / cols
        val cellW = w / cols
        val cellH = h / (rows + 0.5f)
        val offsetY = if (col % 2 == 1) cellH * 0.5f else 0f
        return PointF(
            minX + (col + 0.5f) * cellW,
            minY + (row + 0.5f) * cellH + offsetY
        )
    }
}
