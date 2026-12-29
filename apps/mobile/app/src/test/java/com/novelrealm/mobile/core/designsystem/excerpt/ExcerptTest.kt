package com.novelrealm.mobile.core.designsystem.excerpt

import org.junit.Assert.assertEquals
import org.junit.Test

class ExcerptTest {
    @Test
    fun paragraphsFollowOneAnotherOnRunningLines() {
        assertEquals("The train left. Nobody waved.", " The train left.\n\nNobody waved. ".onRunningLines())
        assertEquals("Nobody waved.", "Nobody\r\n  waved.".onRunningLines())
    }

    @Test
    fun aNoBreakSpaceStaysBetweenAWordAndItsMark() {
        assertEquals("«\u00A0Où\u202F?\u00A0» dit-il", "«\u00A0Où\u202F?\u00A0»\n\ndit-il".onRunningLines())
    }

    @Test
    fun anExcerptThatFitsIsWhole() {
        assertEquals("One two", "One\ntwo".excerpt(7))
    }

    @Test
    fun aLongerOneIsCutAfterAWholeEmojiAndWithoutASpaceBeforeTheEllipsis() {
        val moon = String(Character.toChars(0x1F319))

        assertEquals("One$moon…", "One$moon two".excerpt(4))
        assertEquals("One$moon…", "One$moon two".excerpt(5))
    }
}
