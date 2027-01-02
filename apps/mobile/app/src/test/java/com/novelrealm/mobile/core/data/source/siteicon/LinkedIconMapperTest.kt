package com.novelrealm.mobile.core.data.source.siteicon

import android.content.Context
import coil3.request.Options
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class LinkedIconMapperTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private fun addressOf(url: String) = LinkedIconMapper().map(LinkedIcon(url), Options(context))

    @Test
    fun theLogoOfAnExtensionIsAskedForOverHttpsAlone() {
        assertEquals("https://repository.example/logo.png", addressOf("https://repository.example/logo.png"))
        assertNull(addressOf("http://repository.example/logo.png"))
    }
}
