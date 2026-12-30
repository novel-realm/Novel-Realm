package com.novelrealm.mobile.core.carddraw.matter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import java.io.InputStream
import java.lang.ref.SoftReference
import kotlin.math.roundToInt

internal enum class Relief(private val tile: String) {
    GRAIN("grain"),
    PAPER("paper"),
    CLOTH("cloth");

    private var cached = SoftReference<MutableList<Bitmap>>(null)

    fun open(): InputStream = checkNotNull(
        Relief::class.java.getResourceAsStream("/com/novelrealm/mobile/core/carddraw/matter/$tile.png"),
    )

    @Synchronized
    private fun bitmap(level: Int): Bitmap {
        val levels = cached.get() ?: mutableListOf(
            open().use { checkNotNull(BitmapFactory.decodeStream(it)) },
        ).also { cached = SoftReference(it) }

        // A software bitmap shader can ignore mipmap hints, turning the weave into a checkerboard.
        while (levels.size <= level) {
            levels.add(levels.last().halfSize())
        }

        return levels[level]
    }

    fun draw(canvas: Canvas, strength: Float) {
        if (strength <= 0) return

        val level = textureLevel(canvas.width)
        val bitmap = bitmap(level)
        val pitch = (1 shl level).toFloat()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                setLocalMatrix(Matrix().apply { setScale(pitch, pitch) })
            }

            alpha = (strength.coerceAtMost(1f) * CardContrast.CHANNEL).roundToInt()
        }

        canvas.drawRect(0f, 0f, CardPress.WIDTH, CardRatio.STORY.height.toFloat(), paint)
    }
}
