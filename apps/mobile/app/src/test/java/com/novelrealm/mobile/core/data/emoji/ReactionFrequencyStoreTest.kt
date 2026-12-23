package com.novelrealm.mobile.core.data.emoji

import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

private val READER = AccountKey("7")
private val OTHER = AccountKey("8")
private const val SYNCED_AT = 1_000L

/** The emoji habits belong to the account: the next member of the phone starts from their own. */
class ReactionFrequencyStoreTest {

    private val storage = InMemorySharedPreferences()

    private fun store(account: AccountKey) = ReactionFrequencyStore(storage).apply { onSessionStarted(account) }

    private fun habits() = ReactionFrequency(
        entries = mapOf("😭" to FrecencyEntry(score = 4.0, lastUsed = SYNCED_AT)),
        tones = mapOf("👍" to "👍🏽"),
        syncedAt = SYNCED_AT,
    )

    @Test
    fun theNextAccountStartsFromNothingAndThePreviousFindsItsHabitsAgain() {
        val store = store(READER)
        store.update { habits() }

        store.onSessionEnded()
        store.onSessionStarted(OTHER)

        assertEquals(ReactionFrequency(), store.frequency.value)

        store.onSessionEnded()
        store.onSessionStarted(READER)

        assertEquals(habits(), store.frequency.value)
    }

    @Test
    fun theHabitsKeptBeforeAccountsGoToTheFirstAccountThatSignsIn() {
        storage.edit().putString("frequency", Json.encodeToString(ReactionFrequency.serializer(), habits())).apply()

        assertEquals(habits(), store(READER).frequency.value)
        assertEquals(ReactionFrequency(), store(OTHER).frequency.value)
    }

    @Test
    fun signedOutAReactionChangesNoAccountsHabits() {
        val store = store(READER)

        store.onSessionEnded()
        store.update { habits() }

        assertEquals(ReactionFrequency(), store(READER).frequency.value)
    }

    @Test
    fun aDeletedAccountLeavesNoHabitOnTheDevice() {
        val store = store(READER)
        store.update { habits() }

        store.onSessionEnded()
        store.forget(7)

        assertEquals(ReactionFrequency(), store(READER).frequency.value)
    }
}
