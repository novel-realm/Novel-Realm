package com.novelrealm.baselineprofile.social

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.novelrealm.baselineprofile.journey.ITERATIONS
import com.novelrealm.baselineprofile.journey.JourneyRule
import com.novelrealm.baselineprofile.journey.awaitLibrary
import com.novelrealm.baselineprofile.journey.openProfile
import com.novelrealm.baselineprofile.journey.signInOnce
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The frames of the social screens: the Fil and its posts, the bubble, the gallery of quote cards and La Forge, the
 * editing of the profile's showcase, pinned quote and shared shelves, the member lists and the public profile of
 * another member. Each journey also checks that its screen shows its content, and none writes to the server. Each
 * iteration starts a new process on the library, then goes where the measurement starts.
 *
 * The shelf a member shares (SharedShelfRoute) has no journey: no member of the development data shares one, and
 * sharing one is a write.
 */
class SocialJourneys {

    @get:Rule
    val benchmark = JourneyRule()

    private val instrumented = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun signIn() {
        signInOnce()
        instrumented.killTargetApp()
    }

    @After
    fun leave() = instrumented.killTargetApp()

    @Test
    fun openFeed() = journey(setup = {}) { device.openFeed() }

    @Test
    fun scrollFeed() = journey(setup = { device.openFeed() }) { device.scrollFeed() }

    @Test
    fun openPostAndBack() = journey(setup = { device.openFeed() }) {
        device.openPost()
        device.backToFeed()
    }

    @Test
    fun openBubbleAndClose() = journey(setup = { device.openFeed() }) { device.browseBubble() }

    @Test
    fun browseGallery() = journey(setup = {
        device.openProfile()
        device.revealQuoteCards()
    }) {
        device.openGallery()
        device.swipeGallery()
        device.closeGallery()
    }

    @Test
    fun forgeCard() = journey(setup = {
        device.openProfile()
        device.openGallery()
    }) { device.forgeCard() }

    @Test
    fun browseShowcase() = journey(setup = { editProfile() }) { device.browseShowcase() }

    @Test
    fun browsePinnedQuote() = journey(setup = { editProfile() }) { device.browsePinnedQuote() }

    @Test
    fun browseSharedShelves() = journey(setup = { editProfile() }) { device.browseSharedShelves() }

    @Test
    fun browseMemberLists() = journey(setup = { device.openProfile() }) {
        device.openFollowers()
        device.browseMemberLists()
    }

    @Test
    fun openMemberProfile() = journey(setup = {
        device.openProfile()
        device.openFollowers()
    }) { device.openVisitedMember() }

    @Test
    fun browseMemberProfile() = journey(setup = {
        device.openProfile()
        device.openFollowers()
        device.openVisitedMember()
    }) { device.browseVisitedMember() }

    private fun MacrobenchmarkScope.editProfile() {
        device.openProfile()
        device.openEditProfile()
    }

    private fun journey(setup: MacrobenchmarkScope.() -> Unit, measure: MacrobenchmarkScope.() -> Unit) =
        benchmark.measureRepeated(
            iterations = ITERATIONS,
            setupBlock = {
                killProcess()
                startActivityAndWait()
                device.awaitLibrary()
                setup()
            },
            measureBlock = measure,
        )
}
