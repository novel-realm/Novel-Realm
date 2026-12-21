package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TOKEN = "header.payload.signature"
private val DATA = mapOf("recipientId" to "7", "notificationId" to "30", "seq" to "51", "type" to "MENTION")

class PushHandlerTest {

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val store = PushStore(InMemorySharedPreferences())
    private val shown = mutableListOf<Long>()
    private var changes = 0
    private val handler = PushHandler(session, store, onChange = { changes++ }) { shown += it }

    @Test
    fun aFirstHintCannotSkipAnEarlierUnseenSequence() {
        session.onAuthenticated(TOKEN, "Lectrice", userId = 7)

        handler.onMessage(DATA)

        assertEquals(listOf(51L), shown)
        assertEquals(0L, store.highestSeq.value)
    }

    @Test
    fun aPushForAnotherAccountIsDropped() {
        session.onAuthenticated(TOKEN, "Lectrice", userId = 8)

        handler.onMessage(DATA)

        assertEquals(emptyList<Long>(), shown)
        assertNull(store.highestSeq.value)
    }

    @Test
    fun aPushWhileSignedOutIsDropped() {
        handler.onMessage(DATA)

        assertEquals(emptyList<Long>(), shown)
    }

    @Test
    fun aSessionWithoutTheIdOfItsUserCannotVerifyTheRecipient() {
        session.onAuthenticated(TOKEN, "Lectrice")

        handler.onMessage(DATA)

        assertEquals(0, shown.size)
    }

    @Test
    fun aPushWithoutItsIdIsDropped() {
        session.onAuthenticated(TOKEN, "Lectrice", userId = 7)

        handler.onMessage(DATA - "notificationId")

        assertEquals(emptyList<Long>(), shown)
    }

    @Test
    fun aReadSignalRefreshesOnlyItsRecipientWithoutPostingOrMovingTheCursor() {
        session.onAuthenticated(TOKEN, "Lectrice", userId = 7)
        handler.onMessage(mapOf("recipientId" to "8", "sync" to "notification-read"))
        handler.onMessage(mapOf("recipientId" to "7", "sync" to "notification-read"))

        assertEquals(1, changes)
        assertEquals(emptyList<Long>(), shown)
        assertNull(store.highestSeq.value)
    }
}
