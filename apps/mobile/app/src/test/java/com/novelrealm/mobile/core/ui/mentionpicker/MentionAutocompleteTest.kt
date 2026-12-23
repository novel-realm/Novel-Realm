package com.novelrealm.mobile.core.ui.mentionpicker

import com.novelrealm.client.model.ConversationRole
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.account.MentionQuery
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val Place = MentionPlace.Chapter(chapterId = 7, replyTo = 11)
private val Bob = mentionSuggestion(id = 2, pseudo = "Bob", role = ConversationRole.REPLIED_AUTHOR)
private val Carole = mentionSuggestion(id = 3, pseudo = "Carole", role = ConversationRole.CHAPTER_COMMENTER)
private val Camille = mentionSuggestion(id = 4, pseudo = "Camille")
private val JeanPierre = mentionSuggestion(id = 5, pseudo = "Jean Pierre")

@OptIn(ExperimentalCoroutinesApi::class)
class MentionAutocompleteTest {

    private val apis = FakeMentionApis().apply {
        onSuggest = { (_, query) ->
            when (query) {
                "" -> listOf(Bob, Carole)
                "Jean" -> listOf(JeanPierre)
                else -> listOf(Carole, Camille).filter { it.pseudo.startsWith(query.orEmpty()) }
            }
        }
    }

    private val received = mutableListOf<MentionSuggestionsUiState>()
    private var place: MentionPlace? = Place

    @Test
    fun movingTheCaretOutsideTheTokenClosesSuggestionsAndCancelsTheSearch() = runTest {
        val autocomplete = autocomplete()
        val draft = "Merci @A pour le conseil"

        autocomplete.suggest(draft, 8)
        autocomplete.suggest(draft, 2)
        advanceTimeBy(MENTION_SEARCH_DEBOUNCE_MILLIS * 2)

        assertEquals(MentionSuggestionsUiState.Closed, received.last())
        assertEquals(emptyList<MentionQuery>(), apis.queries)
    }

    @Test
    fun aBareAtAsksAtOnceForThePeopleOfTheConversation() = runTest {
        autocomplete().suggest("Salut @")
        runCurrent()

        assertEquals(listOf(MentionQuery(Place, "")), apis.queries)
        assertEquals(MentionSuggestionsUiState("", emptyList(), loading = true), received.first())
        assertEquals(MentionSuggestionsUiState("", listOf(Bob, Carole)), received.last())
    }

    @Test
    fun aDraftWithoutAnAtTokenOrWithoutAPlaceStaysClosed() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("Salut")
        place = null
        autocomplete.suggest("@")
        advanceUntilIdle()

        assertEquals(emptyList<MentionSuggestionsUiState>(), received)
        assertEquals(emptyList<MentionQuery>(), apis.queries)
    }

    @Test
    fun aNameIsSearchedOnceTypingPausesWhileTheListKeepsWhatStillMatches() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@")
        runCurrent()
        autocomplete.suggest("@C")
        advanceTimeBy(MENTION_SEARCH_DEBOUNCE_MILLIS / 2)
        autocomplete.suggest("@Ca")

        assertEquals(MentionSuggestionsUiState("Ca", listOf(Carole), loading = true), received.last())

        advanceTimeBy(MENTION_SEARCH_DEBOUNCE_MILLIS + 1)

        assertEquals(listOf("", "Ca"), apis.queries.map { it.query })
        assertEquals(MentionSuggestionsUiState("Ca", listOf(Carole, Camille)), received.last())
    }

    @Test
    fun anAnswerAlreadyReceivedIsShownAgainWithoutAsking() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@Ca")
        advanceUntilIdle()
        autocomplete.suggest("@Car")
        advanceUntilIdle()
        autocomplete.suggest("@Ca")

        assertEquals(listOf("Ca", "Car"), apis.queries.map { it.query })
        assertEquals(MentionSuggestionsUiState("Ca", listOf(Carole, Camille)), received.last())
    }

    @Test
    fun aSpaceEndsTheMentionUnlessAPseudoShownHoldsIt() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@Jean")
        advanceUntilIdle()
        autocomplete.suggest("@Jean ")

        assertEquals(MentionSuggestionsUiState("Jean ", listOf(JeanPierre)), received.last())

        autocomplete.suggest("@Jean merci")

        assertFalse(received.last().isOpen)
        assertEquals(listOf("Jean"), apis.queries.map { it.query })
    }

    @Test
    fun aSpaceRightAfterTheAtClosesTheList() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@")
        runCurrent()
        autocomplete.suggest("@ ")

        assertEquals(MentionSuggestionsUiState.Closed, received.last())
    }

    @Test
    fun aFailedSearchKeepsWhatIsShownOrClosesAnEmptyList() = runTest {
        val failing = FakeMentionApis().apply { onSuggest = { throw IOException("offline") } }
        val autocomplete = MentionAutocomplete(userRepository(mentionApis = failing)::mentionSuggestions,
            this, { Place }) { received += it }

        autocomplete.suggest("@Car")
        advanceUntilIdle()

        assertEquals(MentionSuggestionsUiState.Closed, received.last())
    }

    @Test
    fun thePeopleThePhoneKnowsStandInUntilTheServerAnswersOrFails() = runTest {
        val failing = FakeMentionApis().apply { onSuggest = { throw IOException("offline") } }
        val autocomplete = MentionAutocomplete(userRepository(mentionApis = failing)::mentionSuggestions,
            this, { Place }, known = { _, query -> narrowSuggestions(listOf(Bob, Carole), query) }) { received += it }

        autocomplete.suggest("@Car")

        assertEquals(MentionSuggestionsUiState("Car", listOf(Carole), loading = true), received.last())

        advanceUntilIdle()

        assertEquals(MentionSuggestionsUiState("Car", listOf(Carole)), received.last())
    }

    @Test
    fun aDismissedAtStaysClosedUntilAnotherAtIsTyped() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@C")
        autocomplete.dismiss("@C")
        autocomplete.suggest("@Ca")
        advanceUntilIdle()

        assertEquals(MentionSuggestionsUiState.Closed, received.last())
        assertEquals(emptyList<MentionQuery>(), apis.queries)

        autocomplete.suggest("@Ca et @")
        advanceUntilIdle()

        assertTrue(received.last().isOpen)
    }

    @Test
    fun aCancelledSearchSuggestsNothing() = runTest {
        val autocomplete = autocomplete()

        autocomplete.suggest("@Car")
        autocomplete.cancelSearch()
        advanceUntilIdle()

        assertEquals(1, received.size)
        assertEquals(emptyList<MentionQuery>(), apis.queries)
    }

    @Test
    fun onlyDistinctWholeHandlesSurviveAnEditToALongerName() = runTest {
        val autocomplete = autocomplete()

        autocomplete.remember(2, "Jean")
        autocomplete.remember(3, "Jean Pierre")

        assertEquals(listOf(3L), autocomplete.mentionedUserIds("@Jean Pierre, mail@Jean et @Jeanne"))
        assertEquals(listOf(2L, 3L), autocomplete.mentionedUserIds("@Jean Pierre, @Jean et @Jean"))
    }

    @Test
    fun onlyTheMentionsStillInTheTextAreSent() = runTest {
        val autocomplete = autocomplete()

        autocomplete.remember(2, "Bob")
        autocomplete.remember(3, "Carole")

        assertEquals(listOf(3L), autocomplete.mentionedUserIds("Merci @Carole"))

        autocomplete.forget()

        assertEquals(emptyList<Long>(), autocomplete.mentionedUserIds("Merci @Carole"))
    }

    private fun TestScope.autocomplete() =
        MentionAutocomplete(userRepository(mentionApis = apis)::mentionSuggestions, this, { place }) { received += it }
}
