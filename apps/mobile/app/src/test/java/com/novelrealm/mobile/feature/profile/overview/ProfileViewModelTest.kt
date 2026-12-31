package com.novelrealm.mobile.feature.profile.overview

import com.novelrealm.client.model.ReportReason
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.profile.ProfileSources
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.ZoneId
import java.util.Locale
import java.net.HttpURLConnection.HTTP_NOT_FOUND

class ProfileViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val forgotten = mutableListOf<Long>()
    private val api = MemberApiFixture { forgotten.add(it) }
    private var accountsRead = 0
    private var accountFailure: IOException? = null
    private var accountReply: CompletableDeferred<Unit>? = null

    private fun TestScope.profile(vararg arguments: Pair<String, Any?>,
        members: MemberRepository = api.members): ProfileViewModel {
        val account = FakeProfileApi().apply {
            onMe = {
                accountReply?.await()
                accountsRead++
                accountFailure?.let { throw it }
                user(id = MEMBER_ID, pseudo = "Noé")
            }
        }

        val sources = ProfileSources(members, userRepository(profileApi = account))

        return ProfileViewModel(SavedStateHandle(mapOf(*arguments)), sources, api.relationships, api.memberAlerts)
    }

    @Test
    fun bellAppearsForAnAcceptedFollowAndForgetsTheChoiceOnUnfollow() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        page.onAction(ProfileAction.Alerts(FollowAlerts.OFF))
        assertNull(page.uiState.value.alerts)

        page.onAction(ProfileAction.Change(MemberCommand.Follow))
        assertEquals(FollowAlerts.POSTS, page.uiState.value.alerts)
        assertEquals(AlertPrompt.Notice, page.uiState.value.alertPrompt)

        page.onAction(ProfileAction.Alerts(FollowAlerts.REVIEWS))
        assertEquals(FollowAlerts.REVIEWS, api.alerts)
        page.onAction(ProfileAction.Refresh)
        assertEquals(FollowAlerts.REVIEWS, page.uiState.value.alerts)

        page.onAction(ProfileAction.Change(MemberCommand.Unfollow))
        assertNull(page.uiState.value.alerts)
        assertEquals(AlertPrompt.None, page.uiState.value.alertPrompt)
    }

    @Test
    fun bellChangesImmediatelyAndRestoresTheLastConfirmedChoiceOnRefusal() = runTest {
        val reply = CompletableDeferred<Unit>()
        val writes = mutableListOf<Pair<Long, FollowAlerts>>()
        api.relation = MemberRelationStatus.FOLLOWING
        api.alerts = FollowAlerts.POSTS_AND_REPLIES
        api.onAlerts = { id, level ->
            writes += id to level
            reply.await()
        }

        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        page.onAction(ProfileAction.Alerts(FollowAlerts.OFF))
        page.onAction(ProfileAction.Alerts(FollowAlerts.REVIEWS))
        page.onAction(ProfileAction.Refresh)
        assertEquals(FollowAlerts.OFF, page.uiState.value.alerts)
        assertEquals(listOf(MEMBER_ID to FollowAlerts.OFF), writes)

        reply.completeExceptionally(IOException("offline"))
        assertEquals(FollowAlerts.POSTS_AND_REPLIES, page.uiState.value.alerts)
        assertFalse(page.uiState.value.savingAlerts)
        assertEquals(1, page.uiState.value.notices.size)
    }

    @Test
    fun ownerLoadsTheSocialProjectionOfTheAccount() = runTest {
        api.audience = MemberAudience.OWNER

        val page = profile()
        assertTrue(page.uiState.value.loading)

        page.onAction(ProfileAction.Refresh)

        assertTrue(page.uiState.value.owner)
        assertFalse(page.uiState.value.loading)
        assertEquals(listOf(MEMBER_ID to false), api.reads)
        assertEquals(MEMBER_ID, page.uiState.value.profile?.member?.id)
    }

    @Test
    fun unavailableAccountCanRetryAndNeverStartsAProfileRead() = runTest {
        accountFailure = IOException("offline")

        val page = profile()
        page.onAction(ProfileAction.Refresh)
        assertNull(page.uiState.value.profile)
        assertFalse(page.uiState.value.loading)
        assertTrue(api.reads.isEmpty())

        accountFailure = null
        page.onAction(ProfileAction.Refresh)
        assertEquals(MEMBER_ID, page.uiState.value.profile?.member?.id)
        assertNull(page.uiState.value.error)
    }

    @Test
    fun previewRequestsTheVisitorProjectionAndRejectsMemberActions() = runTest {
        api.privateAccount = true

        val page = profile("userId" to MEMBER_ID, "preview" to true)
        page.onAction(ProfileAction.Refresh)
        page.onAction(ProfileAction.Change(MemberCommand.Follow))

        assertEquals(listOf(MEMBER_ID to true), api.reads)
        assertEquals(MemberAudience.LIMITED, page.uiState.value.profile?.audience)
        assertNull(page.uiState.value.profile?.member?.bio)
        assertEquals(0, api.writes)
    }

    @Test
    fun aPrivateRequestCanBeCancelledFromItsButton() = runTest {
        api.privateAccount = true

        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        page.onAction(ProfileAction.Change(MemberCommand.Follow))

        assertTrue(page.uiState.value.notices.isEmpty())
        assertEquals(AlertPrompt.None, page.uiState.value.alertPrompt)
        assertEquals(MemberRelationStatus.REQUESTED, page.uiState.value.profile?.member?.relation)
        assertNull(page.uiState.value.profile?.followerCount)
        assertNull(page.uiState.value.alerts)

        page.onAction(ProfileAction.Change(MemberCommand.CancelRequest))
        assertEquals(MemberRelationStatus.NONE, page.uiState.value.profile?.member?.relation)
        assertEquals(2, api.writes)
    }

    @Test
    fun losingAccessErasesPreviouslyVisibleContentAndAllowsRetry() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)

        api.failure = HttpException(Response.error<Unit>(HTTP_NOT_FOUND, "".toResponseBody()))
        page.onAction(ProfileAction.Refresh)
        assertTrue(page.uiState.value.unavailable)
        assertNull(page.uiState.value.profile)
        assertEquals(listOf(MEMBER_ID), forgotten)

        api.failure = null
        page.onAction(ProfileAction.Refresh)
        assertFalse(page.uiState.value.unavailable)
        assertEquals(MEMBER_ID, page.uiState.value.profile?.member?.id)
    }

    @Test
    fun aFailedFollowKeepsTheRelationAndTheCounterAndAllowsAnotherAttempt() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        api.followFailure = IOException("offline")
        page.onAction(ProfileAction.Change(MemberCommand.Follow))
        assertEquals(MemberRelationStatus.NONE, page.uiState.value.profile?.member?.relation)
        assertEquals(0L, page.uiState.value.profile?.followerCount)
        assertFalse(page.uiState.value.busy)

        page.onAction(ProfileAction.NoticeHandled(page.uiState.value.notices.single().id))
        assertTrue(page.uiState.value.notices.isEmpty())

        api.followFailure = null
        page.onAction(ProfileAction.Change(MemberCommand.Follow))
        assertEquals(MemberRelationStatus.FOLLOWING, page.uiState.value.profile?.member?.relation)
        assertEquals(1L, page.uiState.value.profile?.followerCount)
    }

    @Test
    fun aFailedRefreshAfterPrivateUnfollowCannotRestoreTheOldLibrary() = runTest {
        api.privateAccount = true
        api.relation = MemberRelationStatus.FOLLOWING

        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        api.failure = IOException("offline")
        page.onAction(ProfileAction.Change(MemberCommand.Unfollow))
        assertNull(page.uiState.value.profile)

        api.failure = null

        page.onAction(ProfileAction.Refresh)
        assertTrue(page.uiState.value.notices.isEmpty())
        assertEquals(MemberRelationStatus.NONE, page.uiState.value.profile?.member?.relation)
        assertNull(page.uiState.value.profile?.member?.bio)
    }

    @Test
    fun mutingPreservesTheProfileEvenWhenTheNextReadFails() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)

        api.failure = IOException("offline")
        page.onAction(ProfileAction.Change(MemberCommand.Mute))
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)
        assertEquals(true, page.uiState.value.profile?.muted)
        assertEquals(true, page.uiState.value.profile?.member?.muted)

        api.failure = null
        page.onAction(ProfileAction.Refresh)
        assertTrue(page.uiState.value.notices.isEmpty())
        assertEquals(true, page.uiState.value.profile?.muted)

        page.onAction(ProfileAction.Change(MemberCommand.Unmute))
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)
    }

    @Test
    fun blockingLeavesOnlyTheReportOnTheProfileAndUnblockingBringsItBack() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)

        page.onAction(ProfileAction.Change(MemberCommand.Block))

        val blocked = page.uiState.value
        assertEquals(true, blocked.profile?.blocked)
        assertFalse(blocked.unavailable)
        assertEquals(listOf(MemberAction.REPORT), blocked.profile?.actions)

        page.onAction(ProfileAction.Change(MemberCommand.Unblock))
        assertTrue(page.uiState.value.notices.isEmpty())
        assertEquals(false, page.uiState.value.profile?.blocked)
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)
    }

    @Test
    fun aRefusedBlockKeepsItsConfirmationOpenWithTheReason() = runTest {
        api.blockFailure = IOException("offline")

        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        page.onAction(ProfileAction.AskBlock(open = true))
        page.onAction(ProfileAction.Change(MemberCommand.Block))

        val refused = page.uiState.value
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), refused.blocking?.error)
        assertEquals(false, refused.blocking?.busy)
        assertTrue(refused.notices.isEmpty())

        api.blockFailure = null
        page.onAction(ProfileAction.Change(MemberCommand.Block))

        assertNull(page.uiState.value.blocking)
        assertEquals(true, page.uiState.value.profile?.blocked)
    }

    @Test
    fun reportingABlockedMemberTakesTheReportAwayAndKeepsTheBlock() = runTest {
        api.blocked = true

        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        assertEquals(listOf(MemberAction.REPORT), page.uiState.value.profile?.actions)

        api.relationships.report(MEMBER_ID, ReportReason.HARASSMENT)

        assertEquals(emptyList<MemberAction>(), page.uiState.value.profile?.actions)
        assertEquals(true, page.uiState.value.profile?.blocked)
    }

    @Test
    fun reportingKeepsTheProfileVisibleAndDoesNotMuteOrBlock() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        api.relationships.report(MEMBER_ID + 1, ReportReason.OTHER)
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)

        api.relationships.report(MEMBER_ID, ReportReason.INAPPROPRIATE)
        api.failure = IOException("offline")
        page.onAction(ProfileAction.Refresh)
        assertEquals("Une bio", page.uiState.value.profile?.member?.bio)
        assertTrue(page.uiState.value.notices.isEmpty())

        api.failure = null
        page.onAction(ProfileAction.Refresh)
        assertEquals(MemberAudience.MEMBERS, page.uiState.value.profile?.audience)
        assertEquals(true, page.uiState.value.profile?.reported)
        assertFalse(api.blocked)
        assertFalse(api.muted)
    }

    @Test
    fun aBlockFromTheReportSheetClosesTheProfileStillOnScreen() = runTest {
        val page = profile("userId" to MEMBER_ID)
        page.onAction(ProfileAction.Refresh)
        api.relationships.report(MEMBER_ID, ReportReason.SPAM)
        assertEquals(true, page.uiState.value.profile?.reported)

        api.relationships.change(MEMBER_ID, MemberCommand.Block)

        assertEquals(true, page.uiState.value.profile?.blocked)
        assertFalse(page.uiState.value.loading)
        assertNull(page.uiState.value.profile?.member?.bio)
    }

    @Test
    fun aPullShowsTheRefreshUntilTheProfileArrives() = runTest {
        api.audience = MemberAudience.OWNER

        val page = profile()
        page.onAction(ProfileAction.Pull)

        assertFalse(page.uiState.value.refreshing)
        assertEquals(MEMBER_ID, page.uiState.value.profile?.member?.id)
    }

    @Test
    fun theOwnProfileLeavesWithTheAccountWhenTheDeviceKnowsTheId() = runTest {
        api.audience = MemberAudience.OWNER
        accountReply = CompletableDeferred()

        val page = profile(members = api.signedInMembers)
        page.onAction(ProfileAction.Refresh)

        assertEquals(listOf(MEMBER_ID to false), api.reads)
        assertEquals(MEMBER_ID, page.uiState.value.profile?.member?.id)
        assertEquals(0, accountsRead)

        accountReply?.complete(Unit)
        assertEquals(1, accountsRead)
    }

    @Test
    fun aNewOwnProfileDrawsTheLastOneReadBeforeTheServerAnswers() = runTest {
        api.audience = MemberAudience.OWNER
        profile(members = api.signedInMembers).onAction(ProfileAction.Refresh)

        api.failure = IOException("offline")

        val again = profile(members = api.signedInMembers)
        assertEquals(MEMBER_ID, again.uiState.value.profile?.member?.id)
        assertFalse(again.uiState.value.loading)

        again.onAction(ProfileAction.Refresh)
        assertEquals(MEMBER_ID, again.uiState.value.profile?.member?.id)
        assertNull(profile("userId" to MEMBER_ID, members = api.signedInMembers).uiState.value.profile)
    }

    @Test
    fun theJoiningDateReadsAsAMonthAndAYearInTheDevicesZone() {
        assertEquals("March 2026", memberSinceLabel("2026-03-31T23:30:00Z", ZoneId.of("UTC"), Locale.ENGLISH))
        assertEquals("avril 2026", memberSinceLabel("2026-03-31T23:30:00Z", ZoneId.of("Europe/Paris"), Locale.FRENCH))
        assertNull(memberSinceLabel(null, ZoneId.of("UTC"), Locale.ENGLISH))
    }
}
