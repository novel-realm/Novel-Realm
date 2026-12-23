package com.novelrealm.mobile.feature.messages.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.client.api.MessagingSettingsApi
import com.novelrealm.client.model.EffectiveAudience
import com.novelrealm.client.model.MessagingSettingsRequest
import com.novelrealm.client.model.MessagingSettingsResponse
import com.novelrealm.mobile.core.data.messages.MessagingSettingsRepository
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MessageSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun inheritedAudienceAndFailedReceiptUpdatesKeepTheirRetryPath() {
        val initial = MessagingSettingsResponse(EffectiveAudience.FOLLOWERS, EffectiveAudience.FOLLOWERS, true,
            true, null)
        val saving = CompletableDeferred<MessagingSettingsResponse>()
        var reads = 0
        var patch: MessagingSettingsRequest? = null
        val api = object : MessagingSettingsApi {
            override suspend fun settings(): MessagingSettingsResponse {
                reads++

                return initial
            }

            override suspend fun update(messagingSettingsRequest: MessagingSettingsRequest): MessagingSettingsResponse {
                patch = messagingSettingsRequest

                return saving.await()
            }
        }

        val model = MessageSettingsViewModel(MessagingSettingsRepository(api))
        compose.setContent {
            NovelRealmTheme {
                MessageSettingsScreen(MessageSettingsNavigation {}, viewModel = model)
            }
        }

        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_followers_private)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_who_can_write)).assertIsEnabled()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_read_receipts)).performClick()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_read_receipts)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_who_can_write)).assertIsNotEnabled()
        compose.runOnIdle { saving.completeExceptionally(IOException("disconnected")) }
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.common_retry)).assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_read_receipts)).assertIsEnabled()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_who_can_write)).performClick()
        compose.onNodeWithText(context.getString(com.novelrealm.mobile.R.string.messages_settings_everyone)).assertIsDisplayed()
        assertEquals(MessagingSettingsRequest(readReceipts = false), patch)
        assertEquals(2, reads)
    }
}
