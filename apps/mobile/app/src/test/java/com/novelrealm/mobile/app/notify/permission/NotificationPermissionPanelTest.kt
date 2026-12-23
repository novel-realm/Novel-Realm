package com.novelrealm.mobile.app.notify.permission

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.syncprofile.OpenProfile
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The windows Android was asked for, each open until the test answers it. */
private class PermissionWindows : ActivityResultRegistry(), ActivityResultRegistryOwner {

    val opened = mutableListOf<Int>()

    override val activityResultRegistry: ActivityResultRegistry get() = this

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I,
        options: ActivityOptionsCompat?) {
        opened += requestCode
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NotificationPermissionPanelTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theRequestCountsAsMadeOnlyOnceTheUserAnswered() {
        val store = PushStore(InMemorySharedPreferences())
        val windows = PermissionWindows()
        val permission = NotificationPermissionViewModel(store, OpenProfile(flowOf(ProfileKey.Account(7))))

        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides windows) {
                NotificationPermissionPanel(canAsk = true, permission)
            }
        }

        compose.waitForIdle()
        assertEquals(1, windows.opened.size)
        assertFalse(store.permissionAnswered.value)

        compose.runOnIdle { windows.dispatchResult(windows.opened.single(), false) }
        compose.waitForIdle()

        assertTrue(store.permissionAnswered.value)
        assertEquals(1, windows.opened.size)
    }
}
