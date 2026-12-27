package com.novelrealm.mobile.core.data.composer

import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LocalDraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun draftsStayWithTheirAccountAcrossRestartAndALateWriteCannotUndoDeletion() = runTest {
        var owner: Long? = 40L
        val initial = LocalDraftStore(backgroundScope, { folder.root }) { owner }
        val first = requireNotNull(initial.open())
        first.save("comment", String.serializer(), "First")
        first.save("comment", String.serializer(), "Edited")
        runCurrent()

        val reopened = LocalDraftStore(backgroundScope, { folder.root }) { owner }
        assertEquals("Edited", reopened.open()?.load("comment", String.serializer()))
        owner = 41L

        val second = requireNotNull(reopened.open())
        assertNull(second.load("comment", String.serializer()))
        assertNull(first.load("comment", String.serializer()))
        second.save("comment", String.serializer(), "Second")
        reopened.erase(first.owner)
        first.save("comment", String.serializer(), "Late")
        runCurrent()
        assertEquals("Second", second.load("comment", String.serializer()))

        owner = 40L
        assertNull(reopened.open()?.load("comment", String.serializer()))
        owner = null
        assertNull(reopened.open())
    }

    @Test
    fun aWriteAcceptedBeforeAnAccountSwitchFinishesInTheOriginalFolder() = runTest {
        var owner = 7L
        val store = LocalDraftStore(backgroundScope, { folder.root }) { owner }
        val first = requireNotNull(store.open())
        first.save("post", String.serializer(), "Last edit")

        owner = 8L
        first.save("post", String.serializer(), "Too late")
        runCurrent()

        assertNull(store.open()?.load("post", String.serializer()))

        owner = 7L
        assertEquals("Last edit", first.load("post", String.serializer()))
    }

    @Test
    fun aFailedOpenAndDamagedTextDoNotDisableFutureWrites() = runTest {
        var offline = true
        val store = LocalDraftStore(backgroundScope, { if (offline) throw IOException() else folder.root }) { 1L }
        val current = requireNotNull(store.open())
        assertNull(current.load("draft", String.serializer()))
        offline = false

        val broken = folder.newFolder("1").resolve("draft")
        broken.writeText("{")
        assertNull(current.load("draft", String.serializer()))

        current.save("draft", String.serializer(), "New text")
        assertEquals("New text", current.load("draft", String.serializer()))
    }

    @Test
    fun discardingAndReopeningInOrderDoesNotReviveTheOldText() = runTest {
        val store = LocalDraftStore(backgroundScope, { folder.root }) { 1L }
        val current = requireNotNull(store.open())
        current.save("draft", String.serializer(), "Discard")
        current.clear("draft")

        assertNull(store.open()?.load("draft", String.serializer()))
    }
}
