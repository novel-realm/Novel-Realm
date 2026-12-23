package com.novelrealm.mobile.core.ui.mention

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MentionDraftStateTest {

    @Test
    fun activeMentionTokenReturnsTheTokenTypedAfterAnAtThatOpensAWord() {
        assertEquals("", activeMentionToken("@")?.query)
        assertEquals("Jea", activeMentionToken("Merci @Jea")?.query)
        assertEquals("Jean Pierre", activeMentionToken("@Jean Pierre")?.query)
    }

    @Test
    fun activeMentionTokenIgnoresAnAtInsideAWord() {
        assertNull(activeMentionToken("écris à email@exemple.fr")?.query)
    }

    @Test
    fun activeMentionTokenIgnoresDraftsWithoutAtOrWithALineBreakAfterIt() {
        assertNull(activeMentionToken("bonjour")?.query)
        assertNull(activeMentionToken("@Jean\nla suite")?.query)
    }

    @Test
    fun activeMentionTokenStopsPastThirtyCharacters() {
        assertEquals("a".repeat(30), activeMentionToken("@" + "a".repeat(30))?.query)
        assertNull(activeMentionToken("@" + "a".repeat(31))?.query)
    }

    @Test
    fun activeMentionTokenReadsUpToTheCaretAndSaysWhereItsAtStands() {
        assertEquals(MentionToken(start = 6, query = "Jea"), activeMentionToken("Merci @Jean !", caret = 10))
        assertEquals(MentionToken(start = 0, query = ""), activeMentionToken("@Jean", caret = 1))
        assertNull(activeMentionToken("Merci @Jean", caret = 3))
    }

    @Test
    fun pickingInTheMiddleReplacesOnlyTheTokenAndPlacesTheCaretBeforeTheFollowingWords() {
        val draft = "Merci @Alix pour @Basile"

        assertEquals(MentionEdit("Merci @Alice pour @Basile", 13), replaceMention(draft, 9, "Alice"))
        assertEquals(MentionEdit("Merci @Alix pour @Basile", 2), replaceMention(draft, 2, "Alice"))
        assertEquals(MentionEdit("@Alice !", 7), replaceMention("@AliceX !", 3, "Alice"))
        assertEquals(MentionEdit("@Jean Pierre arrive", 13), replaceMention("@Jean Pierre arrive", 4, "Jean Pierre"))
        assertEquals(MentionEdit("@Alice, oui", 6), replaceMention("@Al, oui", 3, "Alice"))
        assertEquals(MentionEdit("@Ana et @Bob ", 13), replaceMention("@Ana et @B", 10, "Bob"))
        assertEquals(MentionEdit("bonjour", 7), replaceMention("bonjour", 7, "Jean"))
    }
}
