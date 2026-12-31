package com.novelrealm.mobile.feature.messages.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.novelrealm.client.api.MessagingSettingsApi
import com.novelrealm.client.model.AudienceChoice
import com.novelrealm.client.model.EffectiveAudience
import com.novelrealm.client.model.MessagingSettingsRequest
import com.novelrealm.client.model.MessagingSettingsResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messages.MessagingSettingsRepository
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
    private var reads = 0
    private var refusing = false
    private val api = object : MessagingSettingsApi {
        override suspend fun settings(): MessagingSettingsResponse {
            reads++

            return account.await()
        }

        override suspend fun update(messagingSettingsRequest: MessagingSettingsRequest): MessagingSettingsResponse {
            patches += messagingSettingsRequest

            if (refusing) throw IOException("offline")

            return account.await().copy(pushPreviews = messagingSettingsRequest.pushPreviews == true)
        }
    }

    private val model by lazy { MessageSettingsViewModel(MessagingSettingsRepository(api)) }

    private val preview get() = row(R.string.messages_settings_notification_preview)

    private fun row(title: Int) = screen.compose.onNodeWithText(screen.compose.activity.getString(title))

    private fun show() = screen.show { MessageSettingsScreen(MessageSettingsNavigation {}, viewModel = model) }

    private fun refusePreviews() {
        show()
        answer()
        refusing = true
        preview.performClick()
        screen.compose.waitForIdle()
        refusing = false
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
        refusePreviews()
        preview.assertIsOff()

        row(R.string.common_retry).performClick()
        screen.compose.waitForIdle()

        assertEquals(List(2) { MessagingSettingsRequest(pushPreviews = true) }, patches)
        preview.assertIsOn()
        row(R.string.common_retry).assertDoesNotExist()
    }

    @Test
    fun comingBackReadsTheSettingsAndGivesTheRefusedChangeUp() {
        refusePreviews()

        with(screen.compose.activityRule.scenario) {
            moveToState(Lifecycle.State.CREATED)
            moveToState(Lifecycle.State.RESUMED)
        }

        screen.compose.waitForIdle()

        assertEquals(2, reads)
        assertEquals(listOf(MessagingSettingsRequest(pushPreviews = true)), patches)
        preview.assertIsOff()
        row(R.string.common_retry).assertDoesNotExist()
    }

    @Test
    fun thePageHoldsTheThreeSettingsOfThePrivateMessages() {
        show()
        answer()

        row(R.string.notification_channel_direct_title).assertIsDisplayed()
        row(R.string.messages_settings_who_can_write).assertIsEnabled()
        row(R.string.messages_settings_read_receipts).assertIsOn()
        preview.assertIsOff().performClick().assertIsOn()

        assertEquals(listOf(MessagingSettingsRequest(pushPreviews = true)), patches)
    }
}
