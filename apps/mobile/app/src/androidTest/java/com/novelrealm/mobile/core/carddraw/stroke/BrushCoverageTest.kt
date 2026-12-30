package com.novelrealm.mobile.core.carddraw.stroke

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.novelrealm.mobile.core.carddraw.decor.slab
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrushCoverageTest {
    @Test
    fun theWindowAndBrushStillCoverTheBackgroundAtThumbnailSize() {
        val run = TypedText(52f, 130f, listOf(TypedLine(516f, 800f, listOf(TypedRun(84f, 749f)))))
        val window = CardBox(86f, 680f, 994f, 1080f)

        for (width in listOf(112, 1080)) {
            val sample = createBitmap(width, width)
            val canvas = Canvas(sample)
            val scale = width / CardPress.WIDTH
            canvas.scale(scale, scale)

            brush(canvas, run, Color.RED, 4)
            slab(canvas, window, Color.BLACK)

            assertEquals(255, Color.alpha(sample.getPixel(width / 2, (480 * scale).toInt())))
            assertEquals(Color.BLACK, sample.getPixel(width / 2, (810 * scale).toInt()))
            assertEquals(Color.TRANSPARENT, sample.getPixel(width / 2, (600 * scale).toInt()))
            sample.recycle()
        }
    }
}
