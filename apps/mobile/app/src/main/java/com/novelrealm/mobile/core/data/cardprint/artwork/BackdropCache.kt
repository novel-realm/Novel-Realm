package com.novelrealm.mobile.core.data.cardprint.artwork

import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.scale
import com.novelrealm.mobile.core.ui.image.blurredCopy
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.roundToInt

private const val CACHE_COUNT = 12

/**
 * A source picture as a cache key, equal only to a key of the same live object: the identity hash alone may be given
 * again to a new bitmap once the first is collected, and a collected source matches nothing.
 */
internal class SourceIdentity(source: Any) {
    private val reference = WeakReference(source)
    private val hash = System.identityHashCode(source)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true

        val held = reference.get()

        return other is SourceIdentity && held != null && held === other.reference.get()
    }

    override fun hashCode(): Int = hash
}

private data class BlurKey(val source: SourceIdentity, val radius: Int, val width: Int, val height: Int,
    val averaged: Boolean)

/**
 * The blurred copies of the pictures, kept between scenes: a blur is a small bitmap the card scales up, so the stage,
 * the thumbnails and the export draw the same one.
 */
internal class BackdropCache {
    private val blurred = LruCache<BlurKey, Bitmap>(CACHE_COUNT)

    fun picture(source: Bitmap, area: BlurArea): Bitmap {
        if (area.radius <= 0) return source

        val key = BlurKey(SourceIdentity(source), area.radius, area.width.roundToInt(), area.height.roundToInt(),
            area.averaged)

        return synchronized(blurred) {
            blurred.get(key) ?: blur(source, area).also { blurred.put(key, it) }
        }
    }
}

/**
 * The blur of a picture drawn over [width] by [height] pixels. An [averaged] blur shrinks the picture by halves first,
 * so each of its few pixels is the mean of the area it stands for, as the room behind the forge needs.
 */
internal data class BlurArea(val radius: Int, val width: Float, val height: Float, val averaged: Boolean = false)

private fun blur(source: Bitmap, area: BlurArea): Bitmap {
    val scale = max(area.width / source.width, area.height / source.height)
    val factor = (scale / area.radius).coerceAtMost(1f)
    val width = (source.width * factor).roundToInt().coerceAtLeast(1)
    val height = (source.height * factor).roundToInt().coerceAtLeast(1)
    val shrunk = if (area.averaged) halved(source, width, height) else source

    return shrunk.scale(width, height).blurredCopy()
}

/** [source] halved while it stays at least twice [width] by [height], each step a mean of four pixels. */
private fun halved(source: Bitmap, width: Int, height: Int): Bitmap {
    var shrunk = source

    while (shrunk.width >= width * 2 && shrunk.height >= height * 2) {
        shrunk = shrunk.scale(shrunk.width / 2, shrunk.height / 2)
    }

    return shrunk
}
