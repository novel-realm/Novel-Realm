package com.novelrealm.mobile.feature.messages.people

import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.model.CursorPageResponseMemberSummaryResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private val Ada = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Ada")

@OptIn(ExperimentalCoroutinesApi::class)
class MessageMentionsViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val follows = object : MemberFollowApi by unusedApi() {
        override suspend fun following(id: Long, q: String?, cursor: String?, limit: Int?) =
            CursorPageResponseMemberSummaryResponse(emptyList(), null)
    }

    @Test
    fun aNamePutAwayInOneMessageIsSuggestedAgainInTheNext() = runTest(main.dispatcher) {
        val model = viewModel()

        model.onAction(MessageMentionsAction.Write("@A", 2, Ada))
        advanceUntilIdle()
        assertEquals(listOf(Ada.id), model.uiState.value.suggestions.map { it.id })

        model.onAction(MessageMentionsAction.Dismiss("@A", 2))
        model.onAction(MessageMentionsAction.Write("@Ad", 3, Ada))
        advanceUntilIdle()
        assertFalse(model.uiState.value.isOpen)

        model.onAction(MessageMentionsAction.Close)
        model.onAction(MessageMentionsAction.Write("@A", 2, Ada))
        advanceUntilIdle()
        assertTrue(model.uiState.value.isOpen)
    }

    private fun viewModel(): MessageMentionsViewModel {
        val members = MemberApiFixture()
        val profiles = FakeProfileApi().apply { onMe = { user(id = 1, pseudo = "Alice") } }
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })

        return MessageMentionsViewModel(MessageDirectoryRepository(unusedApi(), follows, members.relationships,
            profiles, session, members.members))
    }
}
