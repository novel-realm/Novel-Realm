package com.novelrealm.mobile.core.carddraw.press

import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "fr-rFR", application = ScreenshotApplication::class)
class CardSubjectTest {

    @Test
    fun aCardIsSetInTheLanguageOfItsWorkOrOfThePhoneWhenTheSourceNamesNone() {
        val work = novelRefResponse(3)
        val passage = CardPassage("The night", 3, "Dracula", null, 2, "Arrival", novelRef = work)
        val resources = RuntimeEnvironment.getApplication().resources

        val languages = listOf(work, work.copy(language = "all")).map {
            CardSubject.from(passage.copy(novelRef = it), reader = null, resources).language
        }

        assertEquals(listOf("en", "fr-FR"), languages)
    }
}
