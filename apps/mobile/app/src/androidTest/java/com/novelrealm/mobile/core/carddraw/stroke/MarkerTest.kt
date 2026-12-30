package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkerTest {
    private val run = TypedText(24f, 64f, listOf(TypedLine(52f, 280f, listOf(TypedRun(40f, 280f)))))

    @Test
    fun movingWordsKeepTheHighlighterAndLeaveTheSurroundingLayerClear() {
        val moving = swatch(Color.TRANSPARENT)
        val onWhite = swatch(Color.WHITE)

        assertEquals(Color.TRANSPARENT, moving.getPixel(0, 0))
        assertEquals(onWhite.getPixel(160, 32), moving.getPixel(160, 32))
        assertEquals(255, Color.alpha(moving.getPixel(160, 32)))
        assertTrue(Color.blue(moving.getPixel(160, 32)) < Color.red(moving.getPixel(160, 32)))
    }

    @Test
    fun theFeltStillTakesTheColourOfThePageWhenPrinted() {
        val page = swatch(Color.LTGRAY)
        val white = swatch(Color.WHITE)

        assertEquals(Color.LTGRAY, page.getPixel(0, 0))
        assertTrue(Color.red(page.getPixel(160, 32)) < Color.red(white.getPixel(160, 32)))
    }

    private fun swatch(paper: Int) = createBitmap(320, 80).apply {
        eraseColor(paper)
        felt(Canvas(this), run, Color.RED, 4)
    }
}
