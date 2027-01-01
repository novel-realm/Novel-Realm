package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.link.LinkStanding
import org.junit.Assert.assertEquals
import org.junit.Test

class OutboxPostTest {

    @Test
    fun aPostOnAPrivateNovelIsTheOneThatCannotBeTriedAgain() {
        val retried = LinkStanding.entries.filter {
            OutboxPost(PostDraft(text = "Read"), OutboxPhase.Failed(PostFailure.Unlinked(it))).canRetry
        }

        assertEquals(LinkStanding.entries - LinkStanding.PERSONAL, retried)
    }
}
