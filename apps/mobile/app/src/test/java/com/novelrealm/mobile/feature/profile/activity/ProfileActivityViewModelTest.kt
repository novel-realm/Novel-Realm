package com.novelrealm.mobile.feature.profile.activity

import com.novelrealm.mobile.core.data.publication.PostChange
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileActivityViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val review = socialPost(2, kind = SocialPostKind.REVIEW)
    private val note = socialPost(1)
    private var posts = listOf(review, note)
    private val open = socialPost(note.id, text = "First ending")
    private var waiting: CompletableDeferred<Unit>? = null
    private val previews = mutableListOf<Boolean>()
    private val feed = object : SocialFeedApi by unusedApi() {
        override suspend fun memberPosts(id: Long, cursor: String?, limit: Int?, kind: List<SocialPostKind>?,
            preview: Boolean?): CursorPageResponseSocialPostResponse {
            previews += preview == true
            waiting?.await()

            return CursorPageResponseSocialPostResponse(posts, null)
        }

        override suspend fun post(id: Long, preview: Boolean?) = note.copy(replyCount = 3)

        override suspend fun reveal(id: Long) = open
    }

    private val moderation = object : PostModerationApi by unusedApi() {
        override suspend fun hide(id: Long) = Unit

        override suspend fun unhide(id: Long) = Unit
    }

    private val safety = object : MemberSafetyApi by unusedApi() {
        override suspend fun reportPost(id: Long, socialReportRequest: SocialReportRequest) = Unit
    }

    private val publications = SocialPublicationRepository(feed, unusedApi(), unusedApi(), safety, moderation)

    private fun visitor(preview: Boolean = false): ProfileActivityViewModel {
        val content = ProfileContentRepository(feed, publications, unusedApi(), unusedApi(), unusedApi())
        val member = ProfileTabKey(note.author.id, false, preview, note.author.pseudo)

        return ProfileActivityViewModel(member.savedIn(SavedStateHandle()), content)
    }

    @Test
    fun returningKeepsTheRevealedTextWithFreshCountsOnlyUntilTheAuthorEditsIt() = runTest {
        val hidden = note.copy(spoilerHidden = true)
        posts = listOf(hidden)

        val timeline = visitor()
        timeline.onAction(ProfileActivityAction.Reveal(note.id))
        assertEquals(listOf(open), timeline.uiState.value.page.items)

        posts = listOf(hidden.copy(replyCount = 4, reactionCount = 2))
        timeline.onAction(ProfileActivityAction.Returned)
        assertEquals(listOf(open.copy(replyCount = 4, reactionCount = 2)), timeline.uiState.value.page.items)

        posts = listOf(hidden.copy(updatedAt = "2026-12-06T14:00:00Z", edited = true))
        timeline.onAction(ProfileActivityAction.Returned)
        assertEquals(posts, timeline.uiState.value.page.items)
    }

    @Test
    fun aPostEditedSinceTheListLoadedOpensOnItsNewWords() = runTest {
        posts = listOf(note.copy(spoilerHidden = true, updatedAt = "2026-12-01T12:00:00Z"))

        val timeline = visitor()
        timeline.onAction(ProfileActivityAction.Reveal(note.id))

        assertEquals(listOf(open), timeline.uiState.value.page.items)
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
    fun aPostEditStaysInItsPlaceAndDoesNotRevealTheAuthorsCopyInVisitorPreview() = runTest {
        val timeline = visitor()
        val preview = visitor(preview = true)
        val own = socialPost(4, text = "Before").copy(mine = true)
        val latest = socialPost(5, text = "Latest").copy(mine = true)
        val saved = own.copy(content = own.content?.copy(text = "After"), edited = true)

        publications.announce(PostChange.Published(own))
        publications.announce(PostChange.Published(latest))
        publications.announce(PostChange.Edited(saved))

        assertEquals(listOf(latest, saved, review, note), timeline.uiState.value.page.items)
        assertEquals(posts, preview.uiState.value.page.items)
    }

    @Test
    fun theAuthorCanUndoAWithdrawalFromActivity() = runTest {
        val content = ProfileContentRepository(feed, publications, unusedApi(), unusedApi(), unusedApi())
        val owner = ProfileTabKey(note.author.id, true, false, note.author.pseudo)
        val timeline = ProfileActivityViewModel(owner.savedIn(SavedStateHandle()), content)
        val own = socialPost(4, text = "Hello").copy(mine = true)
        publications.announce(PostChange.Published(own))

        timeline.onAction(ProfileActivityAction.Delete(own))

        val notice = timeline.uiState.value.removals.single().notice.id
        assertEquals(posts, timeline.uiState.value.page.items)

        timeline.onAction(ProfileActivityAction.Resolve(notice, undo = true))

        assertEquals(listOf(own, review, note), timeline.uiState.value.page.items)
    }

    @Test
    fun aPostReadOnItsPageShowsItsNewRepliesInTheProfile() = runTest {
        val timeline = visitor()

        publications.socialPost(note.id, reveal = false)

        assertEquals(listOf(review, note.copy(replyCount = 3)), timeline.uiState.value.page.items)
    }

    @Test
    fun aHeartGivenOnThePageOfAPostShowsInTheProfile() = runTest {
        val timeline = visitor()

        publications.announce(PostChange.Reacted(review.id, reacted = true, count = 2))

        assertEquals(listOf(review.copy(reacted = true, reactionCount = 2), note), timeline.uiState.value.page.items)
    }

    @Test
    fun theOwnerPreviewingTheirProfileReadsTheirPostsAsAMemberDoes() = runTest {
        visitor(preview = true)
        visitor()

        assertEquals(listOf(true, false), previews)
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

    @Test
    fun aPostJustPublishedAndAHeartGivenElsewhereShowWithoutAPull() = runTest {
        val timeline = visitor()
        val published = socialPost(3)

        publications.announce(PostChange.Published(published))
        publications.announce(PostChange.Published(socialPost(4, kind = SocialPostKind.QUOTE)))
        publications.announce(PostChange.Published(socialPost(5).copy(author = note.author.copy(id = 99))))
        publications.announce(PostChange.Reacted(note.id, reacted = true, count = 8))

        assertEquals(listOf(published, review, note.copy(reacted = true, reactionCount = 8)),
            timeline.uiState.value.page.items)
    }
}
