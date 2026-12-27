package com.novelrealm.mobile.feature.profile.quotes.panel

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val MEMBER = 7L
private const val TAKEN_DOWN = 40L

/** The quotes of a profile: what the owner reads in its preview, and the pinned one, which no page of the grid has. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ProfileQuotesViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val shown = socialPost(41, kind = SocialPostKind.QUOTE)
    private val takenDown = socialPost(TAKEN_DOWN, kind = SocialPostKind.QUOTE).copy(mine = true, takenDown = true)
    private val feed = object : SocialFeedApi by unusedApi() {
        override suspend fun memberPosts(id: Long, cursor: String?, limit: Int?, kind: List<SocialPostKind>?,
            preview: Boolean?) =
            CursorPageResponseSocialPostResponse(if (preview == true) listOf(shown) else listOf(shown, takenDown), null)

        override suspend fun post(id: Long, preview: Boolean?) =
            if (preview == true) throw IOException("not found") else takenDown
    }

    private val words = socialPost(42, kind = SocialPostKind.QUOTE, text = "The ending")
    private var listed: SocialPostResponse? = null

    /** What the server answers to a reveal. */
    private var served = words
    private var offline = false
    private val veiledFeed = object : SocialFeedApi by unusedApi() {
        override suspend fun memberPosts(id: Long, cursor: String?, limit: Int?, kind: List<SocialPostKind>?,
            preview: Boolean?) = CursorPageResponseSocialPostResponse(listOfNotNull(listed), null)

        override suspend fun post(id: Long, preview: Boolean?) = words.copy(spoilerHidden = true, content = null)

        override suspend fun reveal(id: Long): SocialPostResponse =
            if (offline) throw IOException("offline") else served
    }

    private fun quotes(preview: Boolean) =
        visited(feed, ProfileTabKey(MEMBER, owner = false, preview, pseudo = "Lectrice", pinnedPostId = TAKEN_DOWN))
            .uiState.value

    private fun visited(feed: SocialFeedApi, member: ProfileTabKey): ProfileQuotesViewModel {
        val publications = SocialPublicationRepository(feed, unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val content = ProfileContentRepository(feed, publications, unusedApi(), unusedApi(), unusedApi())
        val media = CardMediaRepository(RuntimeEnvironment.getApplication(), main.dispatcher)

        return ProfileQuotesViewModel(member.savedIn(SavedStateHandle()), content,
            QuoteRepository(unusedApi(), unusedApi()), media)
    }

    @Test
    fun theOwnerPreviewingTheirProfileReadsTheirQuotesAndTheirPinnedOneAsAMemberDoes() = runTest {
        val preview = quotes(preview = true)

        assertEquals(listOf(shown.id), preview.page.items.map { it.id })
        assertNull(preview.pinned)
        assertEquals(TAKEN_DOWN, quotes(preview = false).pinned?.postId)
    }

    @Test
    fun addingASpoilerMarkClosesAPreviouslyRevealedQuoteOnReturn() {
        listed = words.copy(spoilerHidden = true, content = null)

        val model = visited(veiledFeed, ProfileTabKey(MEMBER, owner = false, preview = false, pseudo = "Lectrice"))
        model.onAction(ProfileQuotesAction.Reveal(model.uiState.value.tiles.single()))
        model.onAction(ProfileQuotesAction.Returned)

        assertNull(model.uiState.value.onlyVeil)

        listed = words.copy(spoiler = true, updatedAt = "2026-12-06T12:00:00Z")
        model.onAction(ProfileQuotesAction.Returned)

        assertEquals(NrVeilReason.Marked, model.uiState.value.onlyVeil)

        model.onAction(ProfileQuotesAction.Reveal(model.uiState.value.tiles.single()))
        assertNull(model.uiState.value.onlyVeil)

        listed = words.copy(spoiler = true, updatedAt = "2026-12-07T12:00:00Z")
        model.onAction(ProfileQuotesAction.Returned)

        assertEquals(NrVeilReason.Marked, model.uiState.value.onlyVeil)
    }

    @Test
    fun aQuoteEditedAndMarkedSinceTheListLoadedOpensOnItsNewWordsAtTheFirstTap() {
        listed = words.copy(spoilerHidden = true, content = null, updatedAt = "2026-12-01T12:00:00Z")
        served = words.copy(spoiler = true)

        val model = visited(veiledFeed, ProfileTabKey(MEMBER, owner = false, preview = false, pseudo = "Lectrice"))
        model.onAction(ProfileQuotesAction.Reveal(model.uiState.value.tiles.single()))

        assertEquals(QuoteTile.of(served), model.uiState.value.tiles.single())
        assertNull(model.uiState.value.onlyVeil)
    }

    private val ProfileQuotesUiState.onlyVeil get() = veil(tiles.single())

    @Test
    fun thePinnedQuoteKeepsItsVeilWithTheReasonThenOpensOnceTheServerAnswers() {
        val member = ProfileTabKey(MEMBER, owner = false, preview = false, pseudo = "Lectrice", pinnedPostId = words.id)
        val model = visited(veiledFeed, member)
        val pinned = checkNotNull(model.uiState.value.pinned)

        offline = true
        model.onAction(ProfileQuotesAction.Reveal(pinned))

        val refused = model.uiState.value
        assertEquals(NrVeilReason.Beyond, refused.pinned?.let(refused::veil))
        assertEquals(setOf(pinned.id), refused.page.revealErrors.keys)

        offline = false
        model.onAction(ProfileQuotesAction.Reveal(pinned))

        val opened = model.uiState.value
        assertEquals(QuoteTile.of(words), opened.pinned)
        assertNull(opened.pinned?.let(opened::veil))
        assertEquals(emptySet<Long>(), opened.page.revealErrors.keys)
    }
}
