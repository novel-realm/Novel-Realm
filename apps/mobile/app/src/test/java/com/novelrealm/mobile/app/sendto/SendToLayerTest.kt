package com.novelrealm.mobile.app.sendto

import androidx.compose.runtime.saveable.SaverScope
import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.ui.sendto.SendItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SendToLayerTest {
    @Test
    fun savingAnOpenSheetPreservesTheChapterLocatorInsideThePost() {
        val ref = ChapterRefResponse("/three", 42, "3.5".toBigDecimal(), 4, "Interlude")
        val book = PostBookResponse("Stoker", 42, 4, ref, "Interlude", coverImageUrl = null, novelId = 5,
            novelRef = null, title = "Dracula")
        val item = SendItem.post(socialPost(1, text = "Read this").copy(book = book))
        val saved = with(SendItemSaver) { SaverScope { true }.save(item) }

        assertEquals(item, SendItemSaver.restore(requireNotNull(saved)))
    }
}
