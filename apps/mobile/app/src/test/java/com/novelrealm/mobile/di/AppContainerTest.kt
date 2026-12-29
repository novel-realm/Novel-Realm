package com.novelrealm.mobile.di

import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The pieces of the container ask for one another: a loop between them compiles, and stops the app as it starts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class AppContainerTest {
    private val container = AppContainer(RuntimeEnvironment.getApplication())

    @After
    fun stop() = container.appScope.cancel()

    @Test
    fun theQuotesOpenBeforeThePostsTheyFollow() {
        assertNotNull(container.quoteRepository)
    }

    @Test
    fun theOutboxOpensBeforeTheCardsOfTheQuotesItSends() {
        assertNotNull(container.composer.outbox)
    }
}
