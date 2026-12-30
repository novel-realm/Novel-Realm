package com.novelrealm.mobile.core.carddraw.matter

import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.stroke.CardRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

private const val RELIEF_SIDE = 512
private const val GRAIN_SIDE = 256
private const val GRAIN_SEED = 9
private const val GRAIN_ALPHA = 16
private const val WRAP = RELIEF_SIDE - 1
private const val THREAD = 8
private const val FIBRES = 15_000
private const val SURFACE_SEED = 17
private const val CORNER = 0.06
private const val NEIGHBOUR = 0.11
private const val CENTER = 0.32
private const val EAST = 0.6
private const val SOUTH = 0.8
private const val LIGHT = 90.0
private const val WHITE = 0xFFFFFF

private fun paper(): IntArray {
    val heights = FloatArray(RELIEF_SIDE * RELIEF_SIDE)
    val random = CardRandom(SURFACE_SEED)

    repeat(FIBRES) {
        var x = random() * RELIEF_SIDE
        var y = random() * RELIEF_SIDE
        var angle = random() * 6.28
        val length = 5 + random() * 13
        val height = (random() - 0.35) * 0.85
        val bend = (random() - 0.5) * 0.16
        var step = 0

        while (step++ < length) {
            val pixel = (y.toInt() and WRAP) * RELIEF_SIDE + (x.toInt() and WRAP)
            heights[pixel] = (heights[pixel] + height).toFloat()
            x += cos(angle)
            y += sin(angle)
            angle += bend
        }
    }

    return illuminate(smooth(heights))
}

private fun cloth(): IntArray {
    val random = CardRandom(SURFACE_SEED)
    val warp = DoubleArray(RELIEF_SIDE + 1) { 0.78 + random() * 0.44 }
    val weft = DoubleArray(RELIEF_SIDE + 1) { 0.78 + random() * 0.44 }
    val curve = DoubleArray(THREAD) { sin(PI * it / THREAD) }
    val heights = FloatArray(RELIEF_SIDE * RELIEF_SIDE)

    for (y in 0 until RELIEF_SIDE) {
        val row = y / THREAD
        val vertical = curve[y % THREAD]

        for (x in 0 until RELIEF_SIDE) {
            val column = x / THREAD
            val horizontal = curve[x % THREAD]
            val over = (column + row) % 2 != 0
            val up = horizontal * warp[column] * (if (over) 1.0 else 0.42) * (0.72 + 0.28 * vertical)
            val across = vertical * weft[row] * (if (over) 0.42 else 1.0) * (0.72 + 0.28 * horizontal)
            val height = maxOf(up, across) * 2.3 + (random() - 0.5) * 0.35
            heights[y * RELIEF_SIDE + x] = height.toFloat()
        }
    }

    return illuminate(smooth(heights))
}

private fun smooth(heights: FloatArray): FloatArray = FloatArray(heights.size) { pixel ->
    val row = pixel / RELIEF_SIDE
    val above = ((row - 1) and WRAP) * RELIEF_SIDE
    val middle = row * RELIEF_SIDE
    val below = ((row + 1) and WRAP) * RELIEF_SIDE
    val left = (pixel - 1) and WRAP
    val x = pixel and WRAP
    val right = (pixel + 1) and WRAP

    (heights[above + left] * CORNER + heights[above + x] * NEIGHBOUR + heights[above + right] * CORNER +
        heights[middle + left] * NEIGHBOUR + heights[pixel] * CENTER + heights[middle + right] * NEIGHBOUR +
        heights[below + left] * CORNER + heights[below + x] * NEIGHBOUR + heights[below + right] * CORNER).toFloat()
}

private fun illuminate(heights: FloatArray): IntArray = IntArray(heights.size) { pixel ->
    val row = pixel / RELIEF_SIDE
    val x = pixel and WRAP
    val right = heights[row * RELIEF_SIDE + ((x + 1) and WRAP)].toDouble()
    val below = heights[((row + 1) and WRAP) * RELIEF_SIDE + x].toDouble()
    val slope = (right - heights[row * RELIEF_SIDE + ((x - 1) and WRAP)]) * EAST +
        (below - heights[((row - 1) and WRAP) * RELIEF_SIDE + x]) * SOUTH

    lighting(slope * LIGHT)
}

private fun lighting(value: Double): Int {
    val opacity = round(abs(value)).toInt().coerceAtMost(CardContrast.CHANNEL)

    return (opacity shl CardContrast.ALPHA) or if (value > 0 && opacity != 0) WHITE else 0
}

class ReliefTest {
    @Test
    fun theGrainBlendsTwoSuccessiveSamplesAtEachPixel() {
        val random = CardRandom(GRAIN_SEED)
        val tile = IntArray(GRAIN_SIDE * GRAIN_SIDE) { lighting((random() + random() - 1) * GRAIN_ALPHA) }

        assertLight(Relief.GRAIN, tile, 348806, -78769448L)
    }

    @Test
    fun thumbnailsAverageNeighboursWithoutChangingTheOriginalWeave() {
        assertEquals(0, textureLevel(1080))
        assertEquals(0, textureLevel(540))
        assertEquals(1, textureLevel(360))
        assertEquals(2, textureLevel(216))
        assertEquals(3, textureLevel(112))
        assertEquals(3, textureLevel(1))
    }

    @Test
    fun thePaperFibresWrapAndCatchTheSameLightAtEveryRepeat() {
        assertLight(Relief.PAPER, paper(), 2555888, 296456291L)
    }

    @Test
    fun theWarpAndWeftKeepTheirOrderAndShadows() {
        assertLight(Relief.CLOTH, cloth(), 10373382, -8041710058L)
    }

    private fun assertLight(texture: Relief, tile: IntArray, total: Int, moment: Long) {
        var sum = 0
        var weighted = 0L

        tile.forEachIndexed { index, argb ->
            val alpha = argb ushr 24
            val light = if (argb and 255 == 0) -alpha else alpha
            sum += alpha
            weighted += (index + 1L) * light
        }

        val image = texture.open().use { ImageIO.read(it) }
        val side = if (texture == Relief.GRAIN) GRAIN_SIDE else RELIEF_SIDE

        assertEquals(side, image.width)
        assertEquals(side, image.height)
        assertArrayEquals(tile, image.getRGB(0, 0, side, side, null, 0, side))
        assertEquals(total, sum)
        assertEquals(moment, weighted)
    }
}
