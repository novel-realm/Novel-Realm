package com.novelrealm.mobile.core.carddraw.picture.art

import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintingTest {
    @Test
    fun novelIdsDrawEvenlyFromTheGalleryAndUnknownNamesReturnToThatNovel() {
        val paintings = (1L..600L).map { Painting.resolve(null, it) }

        assertEquals(6, paintings.distinct().size)
        assertTrue(paintings.groupingBy { it }.eachCount().values.all { it == 100 })
        assertEquals(Painting.ISLAND_OF_THE_DEAD, Painting.resolve(null, 3L))
        assertEquals(Painting.ISLAND_OF_THE_DEAD, Painting.resolve("retired", 3L))
        assertEquals(Painting.NORTH_CAPE, Painting.resolve("north-cape", 3L))
    }

    @Test
    fun everyNameOpensAnAssetAndKeepsItsOwnReadableInks() {
        for (painting in Painting.entries) {
            val palette = painting.palette

            assertEquals(painting, Painting.resolve(painting.id, Long.MAX_VALUE))
            assertTrue(File("src/main/assets", painting.asset).isFile)
            assertTrue(contrastOf(palette.light, palette.deep) >= 7)
            assertTrue(contrastOf(palette.dark, palette.pale) >= 7)
        }
    }
}
