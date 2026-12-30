package com.novelrealm.mobile.feature.gallery.viewer

import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.publication.gifPost
import com.novelrealm.mobile.core.data.publication.socialPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryUiStateTest {
    private val image = GalleryItem("/uploads/a.jpg", null, "Iris", "2026-12-06T10:00:00Z",
        bookLabel = "Shadow Slave", chapterNumber = 12.0)

    @Test
    fun aGifPreviewIsNotAPhotoInTheGallery() {
        assertNull(GalleryRoute.post(gifPost(), 0))
    }

    @Test
    fun aCardHasItsOwnScreenAndNoneInTheGallery() {
        assertNull(GalleryRoute.post(socialPost(8, kind = SocialPostKind.QUOTE, text = "Caption"), 0))
    }

    @Test
    fun theRouteKeepsItsItemsAndAnIndexWithinThem() {
        val route = GalleryRoute.of(listOf(image, image.copy(url = "/uploads/b.jpg")), 7)

        assertEquals(listOf("/uploads/a.jpg", "/uploads/b.jpg"), route.shown().map { it.url })
        assertEquals(1, route.index)
    }

    @Test
    fun anImageLeadsToItsNovelOnlyWhenItsPostHasABook() {
        assertNull(image.novel)
        assertEquals(3L, image.copy(novelId = 3).novel?.serverNovelId)
    }
}
