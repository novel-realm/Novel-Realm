package com.novelrealm.mobile.core.preference.account

import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private val READER = ProfileKey.Account(4)
private val FRIEND = ProfileKey.Account(5)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountPreferenceStoreTest {

    private val signedIn = MutableStateFlow<ProfileKey>(READER)
    private val stores = mutableMapOf<ProfileKey, InMemoryPreferenceStore>()
    private val store = AccountPreferenceStore({ signedIn.value }, signedIn) { profile ->
        stores.getOrPut(profile, ::InMemoryPreferenceStore)
    }

    @Test
    fun aPreferenceHeldByTheAppReadsAndWritesTheSettingsOfTheAccountSignedIn() {
        val fontSize = store.getInt("reader.fontSize", 18)

        fontSize.set(26)
        signedIn.value = FRIEND

        assertEquals(18, fontSize.get())
        assertFalse(fontSize.isSet())

        fontSize.set(14)
        signedIn.value = READER

        assertEquals(26, fontSize.get())
        assertEquals(listOf(26, 14), stores.values.map { it.getAll()["reader.fontSize"] })
    }

    @Test
    fun theChangesFollowTheAccountAndNoLongerHearTheFormerOne() = runTest {
        val dark = store.getBoolean("pureBlack")
        val shown = mutableListOf<Boolean>()
        val held = dark.stateIn(backgroundScope)

        backgroundScope.launch { dark.changes().collect { shown += it } }
        runCurrent()
        dark.set(true)
        runCurrent()
        signedIn.value = FRIEND
        runCurrent()
        stores.getValue(READER).getBoolean("pureBlack").set(false)
        runCurrent()

        assertEquals(listOf(false, true, false), shown)
        assertFalse(held.value)

        dark.set(true)
        runCurrent()

        assertEquals(listOf(false, true, false, true), shown)
    }
}
