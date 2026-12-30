package com.novelrealm.mobile.core.designsystem.tonal

private const val HUE_BINS = 36
private const val DEGREES_PER_BIN = 360.0 / HUE_BINS
private const val MIN_CHROMA = 12.0
internal const val MIN_COLOURFUL_SHARE = 0.03
private const val ALPHA_SHIFT = 24
private const val OPAQUE_ENOUGH = 128

/** Weighted sums in one colour space. Neighbouring bins vote together so a hue split over a boundary can win. */
internal class HueHistogram<T : LabComponents>(private val color: (Double, Double, Double) -> T) {
    private val weight = DoubleArray(HUE_BINS)
    private val tone = DoubleArray(HUE_BINS)
    private val a = DoubleArray(HUE_BINS)
    private val b = DoubleArray(HUE_BINS)

    fun add(point: T, amount: Double) {
        val bin = (point.hue / DEGREES_PER_BIN).toInt() % HUE_BINS

        weight[bin] += amount
        tone[bin] += point.l * amount
        a[bin] += point.a * amount
        b[bin] += point.b * amount
    }

    fun dominant(): T? {
        val leading = (0 until HUE_BINS).maxBy { bin -> neighbourhood(bin).sumOf { weight[it] } }
        val bins = neighbourhood(leading)
        val total = bins.sumOf { weight[it] }

        if (total == 0.0) return null

        return color(bins.sumOf { tone[it] } / total, bins.sumOf { a[it] } / total, bins.sumOf { b[it] } / total)
    }

    private fun neighbourhood(bin: Int) = listOf((bin + HUE_BINS - 1) % HUE_BINS, bin, (bin + 1) % HUE_BINS)
}

internal fun opaqueEnough(pixel: Int): Boolean = pixel ushr ALPHA_SHIFT >= OPAQUE_ENOUGH

/**
 * The colour that best stands for a picture, to seed its scheme: the mean of the hue its most colourful pixels share.
 * Null when the picture is almost grey, as a black and white photo is: it has no colour to give.
 */
fun seedOf(pixels: IntArray): Int? {
    val histogram = HueHistogram(::Lab)
    var opaque = 0
    var colourful = 0

    for (pixel in pixels) {
        if (!opaqueEnough(pixel)) continue

        opaque++

        val lab = labOf(pixel)
        val chroma = lab.chroma

        if (chroma >= MIN_CHROMA) {
            colourful++
            histogram.add(lab, chroma)
        }
    }

    if (opaque == 0 || colourful < opaque * MIN_COLOURFUL_SHARE) return null

    return histogram.dominant()?.let(::argbOf)
}
