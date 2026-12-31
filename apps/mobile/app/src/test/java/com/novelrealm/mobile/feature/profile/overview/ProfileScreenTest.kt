package com.novelrealm.mobile.feature.profile.overview

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.profile.ProfileSources
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.feature.profile.header.ProfileButtons
import com.novelrealm.mobile.feature.profile.header.ProfileHeaderActions
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileScreenTest {
    @get:Rule val screen = ScreenshotRule()
    private val api = MemberApiFixture()

    @Test
    fun aNotificationLeadingToTheProfileShownReadsItAgainOnce() {
        val asked = MutableStateFlow(false)
        api.privateAccount = true
        api.relation = MemberRelationStatus.REQUESTED
        show(ReadAgain(asked) { asked.value = false })
        assertShown(R.string.ui_follow_pending_label)

        api.relation = MemberRelationStatus.NONE
        asked.value = true

        assertShown(R.string.ui_follow_follow_label)
        assertEquals(2, api.reads.size)
        assertEquals(false, asked.value)
    }

    @Test
    fun anOpenProfileStopsOfferingToCancelARequestTheOtherMemberDeclined() {
        api.privateAccount = true
        api.relation = MemberRelationStatus.REQUESTED
        show(ReadAgain.Never)
        assertShown(R.string.ui_follow_pending_label)

        api.relation = MemberRelationStatus.NONE
        screen.compose.mainClock.advanceTimeBy(31_000)

        assertShown(R.string.ui_follow_follow_label)
        assertEquals(2, api.reads.size)
    }

    @Test
    @Config(qualifiers = "fr")
    fun followingOffersTheSameAlertChoicesAsTheBell() {
        follow()

        screen.compose.onNodeWithText("Vous serez prévenu quand ${api.reader.pseudo} publie.").assertIsDisplayed()
        screen.compose.onNodeWithText("Régler").performClick()

        assertShown(R.string.profile_alerts_title)
        assertShown(R.string.profile_alerts_off)
    }

    @Test
    @Config(qualifiers = "fr")
    fun theOfferExpiresAfterFiveSecondsWithoutOpeningTheAlertChoices() {
        follow()
        screen.compose.mainClock.advanceTimeBy(4_000)
        screen.compose.onNodeWithText("Régler").assertIsDisplayed()

        screen.compose.mainClock.advanceTimeBy(1_500)
        screen.compose.onNodeWithText("Régler").assertDoesNotExist()
        screen.compose.onNodeWithText("Ne rien manquer").assertDoesNotExist()
    }

    @Test
    fun anUnknownAlertLevelCanBeReplacedFromTheProfile() {
        api.alerts = Json.decodeFromString<FollowAlerts>("\"HIGHLIGHTS\"")

        val bell = showBell()
        val off = screen.compose.activity.getString(R.string.profile_alerts_off)

        bell.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription)).performClick()
        screen.compose.onNodeWithText(off).performClick()

        bell.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, off))
        assertEquals(FollowAlerts.OFF, api.alerts)
    }

    @Test
    fun theBellShowsTheSavedChoiceAndAnnouncesWhenAlertsTurnOff() {
        val bell = showBell()
        val context = screen.compose.activity
        val levels = listOf(R.string.profile_alerts_posts, R.string.profile_alerts_replies,
            R.string.profile_alerts_reviews, R.string.profile_alerts_off)

        levels.forEachIndexed { index, title ->
            val label = context.getString(title)

            if (index > 0) {
                bell.performClick()
                assertShown(R.string.profile_alerts_title)
                screen.compose.onNodeWithText(label).performClick()
            }

            bell.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label))
        }

        assertEquals(FollowAlerts.OFF, api.alerts)
    }

    private fun follow() {
        val model = viewModel()
        val navigation = ProfileNavigation({}, {}, {}, {}, {})

        model.onAction(ProfileAction.Refresh)
        screen.show {
            val state = model.uiState.collectAsStateWithLifecycle().value

            ProfileContent(state.copy(profile = state.profile?.copy(tabs = emptyList()), similar = false),
                navigation, model::onAction)
        }

        screen.compose.onNodeWithText("Suivre").performClick()
    }

    private fun showBell(): SemanticsNodeInteraction {
        api.relation = MemberRelationStatus.FOLLOWING

        val model = viewModel()
        val navigation = ProfileNavigation({}, {}, {}, {}, {})
        val actions = ProfileHeaderActions(navigation, {}, model::onAction)

        model.onAction(ProfileAction.Refresh)
        screen.show { ProfileButtons(model.uiState.collectAsStateWithLifecycle().value, actions) }

        val name = screen.compose.activity.getString(R.string.profile_alerts_change_description, api.reader.pseudo)

        return screen.compose.onNodeWithContentDescription(name)
    }

    private fun assertShown(label: Int) {
        screen.compose.onNodeWithText(screen.compose.activity.getString(label)).assertIsDisplayed()
    }

    private fun show(readAgain: ReadAgain) {
        viewModel()
        screen.show { ProfileScreen(ProfileNavigation({}, {}, {}, {}, {}, readAgain = readAgain)) }
    }

    private fun viewModel(): ProfileViewModel {
        val sources = ProfileSources(api.members, userRepository())
        val model = ProfileViewModel(SavedStateHandle(mapOf("userId" to MEMBER_ID)), sources, api.relationships,
            api.memberAlerts)
        screen.provide(ProfileViewModel::class.java, model)

        return model
    }
}
