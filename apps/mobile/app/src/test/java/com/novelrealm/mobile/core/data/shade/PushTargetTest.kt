package com.novelrealm.mobile.core.data.shade

import android.content.Intent
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class PushTargetTest {

    @Test
    fun everyTargetReadsBackFromItsIntentAsItWasWritten() {
        val chapter = CommunityChapter(CommunityNovel(7, novelRefResponse(7)), 70, chapterRefResponse(70, 3),
            block = 6, commentId = 12)

        val targets = AlertPlace.entries.map(PushTarget::of) + listOf(
            PushTarget.book("7", novelId = 1), PushTarget.book("7", novelId = 1, chapterId = 10),
            PushTarget.notice("bell-30", 7, setOf("bell-30", "bell-31"), chapter),
            PushTarget(91, conversationId = 5, recipientId = 7),
        )

        assertEquals(targets, targets.map { pushTargetOf(it.writeTo(Intent())) })
    }

    @Test
    fun anIntentWithoutATargetOpensTheAppAlone() {
        assertNull(pushTargetOf(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun socialIdsCannotCollideWithCommentIds() {
        assertEquals(2, setOf(PushTarget.notice("bell-1", 7), PushTarget.notice("social-1", 7)).size)
    }

    @Test
    fun localBookIdsCannotLeakIntoServerTargets() {
        assertNull(PushTarget.notice("bell-1", 7).novelId)
    }
}
