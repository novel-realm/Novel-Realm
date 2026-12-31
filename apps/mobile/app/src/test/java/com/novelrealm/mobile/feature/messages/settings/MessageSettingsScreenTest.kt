package com.novelrealm.mobile.feature.messages.settings

import com.novelrealm.client.api.MessagingSettingsApi
import com.novelrealm.client.model.AudienceChoice
import com.novelrealm.client.model.EffectiveAudience
import com.novelrealm.client.model.MessagingSettingsRequest
import com.novelrealm.client.model.MessagingSettingsResponse
import com.novelrealm.mobile.core.data.messages.MessagingSettingsRepository
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceSection
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class MessageSettingsScreenTest {
    @get:Rule val screen = ScreenshotRule()

    private val account = CompletableDeferred<MessagingSettingsResponse>()
    private val patches = mutableListOf<MessagingSettingsRequest>()
    private var refusing = false
    private val api = object : MessagingSettingsApi {
        override suspend fun settings(): MessagingSettingsResponse = account.await()

        override suspend fun update(messagingSettingsRequest: MessagingSettingsRequest): MessagingSettingsResponse {
            patches += messagingSettingsRequest

            if (refusing) throw IOException("offline")

            return account.await().copy(pushPreviews = messagingSettingsRequest.pushPreviews == true)
        }
    }

    private var section = PreferenceSection()

    private val preview get() = (section.rows.single() as Preference.Group).items.single() as Preference.Switch

    private fun show() {
        val model = MessageSettingsViewModel(MessagingSettingsRepository(api))
        screen.show {
            section = messageNotificationScreen(model)
        }
    }

    private fun answer() {
        account.complete(MessagingSettingsResponse(EffectiveAudience.EVERYONE, EffectiveAudience.EVERYONE, false,
            true, null))
        screen.compose.waitForIdle()
    }

    @Test
    fun aPrivateProfileOffersItsFollowersFirstWhateverTheMemberChose() {
        assertEquals(listOf("FOLLOWERS", "EVERYONE", "FOLLOWING", "NOBODY"),
            audienceChoices(EffectiveAudience.FOLLOWERS).keys.toList())
        assertEquals(listOf("EVERYONE", "FOLLOWING", "NOBODY"),
            audienceChoices(EffectiveAudience.EVERYONE).keys.toList())
        assertEquals(audienceChoices(EffectiveAudience.EVERYONE), audienceChoices(null))
    }

    @Test
    fun choosingTheFollowersGivesTheDefaultBackAndAnyOtherIsAChoice() {
        assertEquals(MessagingSettingsRequest(useProfileDefault = true), audienceChange("FOLLOWERS"))
        assertEquals(MessagingSettingsRequest(whoCanWrite = AudienceChoice.NOBODY), audienceChange("NOBODY"))
    }

    @Test
    fun aRefusedChangeIsSentAgainByTheRetry() {
        show()
        answer()
        refusing = true
        screen.compose.runOnIdle { preview.onChange(true) }
        screen.compose.waitForIdle()

        refusing = false
        screen.compose.runOnIdle { checkNotNull(section.feedback.banner?.action).onClick() }
        screen.compose.waitForIdle()

        assertEquals(List(2) { MessagingSettingsRequest(pushPreviews = true) }, patches)
        assertEquals(true, preview.checked)
        assertEquals(NrScreenFeedback.Ready, section.feedback)
    }

    @Test
    fun thePreviewShowsTheServerDefaultDisabledUntilTheAccountAnswers() {
        show()

        assertEquals(listOf(true, true, false), listOf(preview.visible, preview.checked, preview.options.enabled))

        answer()

        assertEquals(listOf(true, false, true), listOf(preview.visible, preview.checked, preview.options.enabled))
    }

    @Test
    fun thePreviewIsChangedFromTheNotifications() {
        show()
        answer()

        screen.compose.runOnIdle { preview.onChange(true) }
        screen.compose.waitForIdle()

        assertEquals(listOf(MessagingSettingsRequest(pushPreviews = true)), patches)
        assertEquals(true, preview.checked)
    }
}
