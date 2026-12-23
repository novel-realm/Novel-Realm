package com.novelrealm.mobile.core.ui.person

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class PersonSuggestionsTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val four = SuggestedReaders((1L..4L).map(::suggestion), loaded = true)
    private val said = mutableListOf<MemberFeedback>()
    private val asked = mutableListOf<String>()
    private val events = SuggestionEvents({}, {}, { asked += "dismiss $it" }, { asked += "message $it" }, {},
        { said += it })

    @Test
    fun aCarouselStartsWithFourReadersAndFoldsAwayOnceEachWasActedUpon() {
        assertTrue(four.carouselShown)
        assertFalse(four.copy(rows = four.rows.take(3)).carouselShown)
        assertTrue(four.copy(rows = four.rows.take(3), touched = setOf(4)).carouselShown)
        assertFalse(four.copy(touched = setOf(1, 2, 3, 4)).carouselShown)
        assertFalse(four.copy(failed = true).carouselShown)
        assertFalse(four.copy(loaded = false).carouselShown)
    }

    @Test
    fun aFailedFollowIsHandedToTheScreenOnceEach() {
        val readers = mutableStateOf(four)
        val lost = MemberFeedback(ApiResult.Error(null, "offline"))
        val refused = MemberFeedback(ApiResult.Error(500, "refused"))

        screen.show { PersonCarousel(readers.value, events) }
        compose.onNodeWithText(compose.activity.getString(R.string.ui_person_suggestions_title)).assertIsDisplayed()
        assertEquals(emptyList<MemberFeedback>(), said)

        compose.runOnIdle { readers.value = four.copy(notices = listOf(lost)) }
        compose.runOnIdle { readers.value = four.copy(notices = listOf(refused)) }

        compose.runOnIdle { assertEquals(listOf(lost, refused), said) }
    }

    @Test
    fun aHeldSuggestionOffersTheSameThreeChoicesInACarouselAndInAList() {
        val carousel = mutableStateOf(true)

        screen.show {
            if (carousel.value) PersonCarousel(four, events) else SuggestionsSection(four, shown = 2, events)
        }

        val inTheCarousel = hold("Reader 1")
        pick(R.string.ui_person_send_a_message_label)
        compose.runOnIdle { carousel.value = false }

        val inTheList = hold("Reader 2")
        pick(R.string.ui_person_stop_suggesting_label)

        assertEquals(listOf(true, true, true), inTheCarousel)
        assertEquals(inTheCarousel, inTheList)
        assertEquals(listOf("message 1", "dismiss 2"), asked)
    }

    /** Holds the row or the card of [pseudo], and tells which of the three choices its menu shows. */
    private fun hold(pseudo: String): List<Boolean> {
        compose.onNodeWithText(pseudo).performTouchInput { longClick() }

        return listOf(R.string.ui_person_send_a_message_label, R.string.ui_person_stop_suggesting_label,
            R.string.common_report).map { compose.onNodeWithText(text(it)).isDisplayed() }
    }

    private fun pick(label: Int) {
        compose.onNodeWithText(text(label)).performClick()
        compose.waitForIdle()
    }

    private fun text(label: Int) = compose.activity.getString(label)

    private fun suggestion(id: Long) = MemberSuggestionResponse(MemberSummaryResponse(avatarUrl = null, bio = null,
        followsYou = false, id = id, privateProfile = false, pseudo = "Reader $id",
        relation = MemberRelationStatus.NONE), reason = null)
}
