package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoteBoundsTest {
    @Test
    fun theTiltedBoundsEncloseEveryLineIncludingAnOffsetAfterABlankLine() {
        val fonts = ForgeFonts(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = fonts.face(CardVoice.HANDWRITTEN, 400, false)
            textSize = 82f
        }

        val words = "A whisper\n\nunder the stars"
        val bounds = noteBounds(words, pen)
        val origin = PointF(48f, 140f)
        bounds.offset(origin.x, origin.y)
        bounds.inset(-2f, -2f)

        val target = createBitmap(720, 400)
        note(Canvas(target), words, origin, pen)

        val pixels = IntArray(target.width * target.height)
        target.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)

        val ink = pixels.indices.filter { pixels[it] != 0 }

        assertTrue(ink.isNotEmpty())
        assertTrue(bounds.height() > 2 * pen.textSize)
        assertEquals(0, ink.count { !bounds.contains((it % target.width).toFloat(), (it / target.width).toFloat()) })
        assertTrue(noteBounds("  \n", pen).isEmpty)
        target.recycle()
    }
}
