package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.model.PushDeviceRequest
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class PushDeviceRepositoryTest {

    private val api = FakePushDeviceApi()
    private val tokens = FakePushTokenSource()
    private val store = PushStore(InMemorySharedPreferences())
    private val repository = PushDeviceRepository(api, tokens, store, appVersion = "1.4.0")

    @Test
    fun registeringSendsTheTokenTheChannelsAndTheVersion() = runTest {
        val channels = ALL_CHANNELS_ON.copy(disabled = setOf(NoticeKind.COMMENT_REPLY))

        repository.register(channels)

        val expected = PushDeviceRequest(
            notificationsEnabled = true,
            reactionsEnabled = true,
            socialEnabled = false,
            token = "token-1",
            appVersion = "1.4.0",
            directEnabled = true,
            disabledKinds = "COMMENT_REPLY",
        )

        assertEquals(listOf(expected), api.registered)
        assertEquals("token-1", store.registeredToken())
    }

    @Test
    fun aPhoneWithoutPushRegistersNothing() = runTest {
        tokens.token = null

        val result = repository.register(ALL_CHANNELS_ON)

        assertEquals(PushRegistration.Unsupported, result)
        assertEquals(emptyList<PushDeviceRequest>(), api.registered)
    }

    @Test
    fun aReturnToTheAppRegistersOnlyWhenAChannelChanged() = runTest {
        repository.register(ALL_CHANNELS_ON)

        repository.register(ALL_CHANNELS_ON, onlyIfChanged = true)
        repository.register(ALL_CHANNELS_ON.copy(disabled = setOf(NoticeKind.COMMENT_REPLY)), onlyIfChanged = true)

        assertEquals(listOf(true, false), api.registered.map { it.socialEnabled })
    }

    @Test
    fun aFailedRegistrationIsTriedAgainOnTheNextReturn() = runTest {
        api.onRegister = { throw IOException("offline") }
        repository.register(ALL_CHANNELS_ON)
        api.onRegister = {}

        repository.register(ALL_CHANNELS_ON, onlyIfChanged = true)

        assertEquals(2, api.registered.size)
    }

    @Test
    fun unregisteringRemovesTheTokenTheServerKnows() = runTest {
        repository.register(ALL_CHANNELS_ON)

        repository.unregister()

        assertEquals(listOf("token-1"), api.removed)
    }

    @Test
    fun forgettingDeletesTheTokenAndClearsTheSession() = runTest {
        repository.register(ALL_CHANNELS_ON)
        store.recordSeq(5)

        repository.forget()

        assertEquals(1, tokens.deletions)
        assertNull(store.registeredToken())
        assertNull(store.highestSeq.value)
    }

    @Test
    fun forgettingAPhoneNeverRegisteredDeletesNoToken() = runTest {
        repository.forget()

        assertEquals(0, tokens.deletions)
    }
}
