package com.novelrealm.mobile.feature.profile.activity

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProfileActivityViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val review = socialPost(2, kind = SocialPostKind.REVIEW)
    private val note = socialPost(1)
    private val posts = listOf(review, note)
    private var waiting: CompletableDeferred<Unit>? = null
    private val feed = object : SocialFeedApi by unusedApi() {
        override suspend fun memberPosts(id: Long, cursor: String?, limit: Int?, kind: List<SocialPostKind>?):
            CursorPageResponseSocialPostResponse {
            waiting?.await()

            return CursorPageResponseSocialPostResponse(posts, null)
        }
    }

    private val moderation = object : PostModerationApi by unusedApi() {
        override suspend fun hide(id: Long) = Unit

        override suspend fun unhide(id: Long) = Unit
    }

    private val safety = object : MemberSafetyApi by unusedApi() {
        override suspend fun reportPost(id: Long, socialReportRequest: SocialReportRequest) = Unit
    }

    private val publications = SocialPublicationRepository(feed, unusedApi(), unusedApi(), safety, moderation)

    private fun visitor(): ProfileActivityViewModel {
        val outbox = PostOutboxRepository(CoroutineScope(main.dispatcher),
            PostDraftStore(folder.root, { null }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications))
        val content = ProfileContentRepository(feed, publications, unusedApi(), unusedApi(), unusedApi(), outbox)
        val member = ProfileTabKey(note.author.id, false, false, note.author.pseudo)

        return ProfileActivityViewModel(member.savedIn(SavedStateHandle()), content)
    }

    @Test
    fun anOpenProfileFollowsTheHideAndUndoFromTheFeed() = runTest {
        val timeline = visitor()

        publications.hidePost(note, true)
        assertEquals(listOf(review), timeline.uiState.value.page.items)

        publications.hidePost(note, false)
        assertEquals(posts, timeline.uiState.value.page.items)
    }

    @Test
    fun reportingAPostRemovesItEvenIfAnOlderPageArrivesLater() = runTest {
        val timeline = visitor()
        waiting = CompletableDeferred()
        timeline.onAction(ProfileActivityAction.Load(first = true))
        publications.reportPost(review, ReportReason.OTHER)
        assertEquals(listOf(note), timeline.uiState.value.page.items)

        waiting?.complete(Unit)
        assertEquals(listOf(note), timeline.uiState.value.page.items)
    }
}
