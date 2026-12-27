package com.novelrealm.mobile.feature.profile.comments

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.novelrealm.client.api.ChapterCommentApi
import com.novelrealm.client.api.MemberCommentsApi
import com.novelrealm.client.model.CursorPageResponseMemberCommentResponse
import com.novelrealm.client.model.MemberCommentKind
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileCommentsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val deleted = mutableListOf<Long>()
    private val comment = MemberCommentResponse(
        blockIndex = null, body = "Texte", chapterId = 10, chapterNumber = 10, chapterTitle = "",
        createdAt = "2026-12-05T12:00:00Z", edited = false, gifPreviewUrl = null, gifUrl = null, id = 5,
        kind = MemberCommentKind.CHAPTER, likes = 0, mentions = emptyList(), novelCoverUrl = null, novelId = 1,
        novelTitle = "Roman", passageExcerpt = null, reply = false, replyCount = 0, spoiler = false,
        spoilerHidden = false, textHash = null, prevHash = null, nextHash = null, chapterRef = null,
        novelRef = null)

    private var listed = comment
    private var opened = comment
    private val store = ViewModelStore()

    private fun viewModel(owner: Boolean = true): ProfileCommentsViewModel {
        val members = object : MemberCommentsApi by unusedApi<MemberCommentsApi>() {
            override suspend fun comments(id: Long, cursor: String?, limit: Int?, preview: Boolean?) =
                CursorPageResponseMemberCommentResponse(listOf(listed), null)

            override suspend fun reveal(id: Long, kind: MemberCommentKind, commentId: Long) = opened
        }

        val chapters = object : ChapterCommentApi by unusedApi<ChapterCommentApi>() {
            override suspend fun delete(commentId: Long) {
                deleted += commentId
            }
        }

        val publications = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val content = ProfileContentRepository(unusedApi(), publications, members, unusedApi(), unusedApi())
        val member = ProfileTabKey(1, owner, preview = false, pseudo = "qa")
        val created = ProfileCommentsViewModel(member.savedIn(SavedStateHandle()),
            content, CommentRepository(chapters, unusedApi()), PassageRepository(unusedApi(), unusedApi()))

        return ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = created as T
        })[ProfileCommentsViewModel::class.java]
    }

    @Test
    fun returningToARevealedCommentKeepsItsWordsButRefreshesItsCountsAndSpoilerMark() {
        listed = comment.copy(spoilerHidden = true, body = null)

        val model = viewModel(owner = false)
        model.onAction(ProfileCommentsAction.Reveal(listed))
        assertEquals(comment, model.uiState.value.rows.single().comment)

        listed = listed.copy(likes = 3, replyCount = 2)
        model.onAction(ProfileCommentsAction.Returned)
        assertEquals(comment.copy(likes = 3, replyCount = 2), model.uiState.value.rows.single().comment)

        listed = listed.copy(spoiler = true, edited = true)
        model.onAction(ProfileCommentsAction.Returned)
        assertEquals(listed, model.uiState.value.rows.single().comment)

        listed = listed.copy(spoilerHidden = false, body = "Edited ending")
        model.onAction(ProfileCommentsAction.Returned)
        assertEquals(listed, model.uiState.value.rows.single().comment)
        store.clear()
    }

    @Test
    fun aCommentEditedSinceTheListLoadedOpensOnItsNewWords() {
        listed = comment.copy(spoilerHidden = true, body = null)
        opened = comment.copy(edited = true, body = "Edited ending")

        val model = viewModel(owner = false)
        model.onAction(ProfileCommentsAction.Reveal(listed))

        assertEquals(opened, model.uiState.value.rows.single().comment)
        store.clear()
    }

    @Test
    fun aDeletionStillUndoableIsSentWhenTheProfileLeaves() {
        val viewModel = viewModel()

        viewModel.onAction(ProfileCommentsAction.Delete(comment))
        assertEquals(0, viewModel.uiState.value.rows.size)
        assertEquals(emptyList<Long>(), deleted)

        store.clear()

        assertEquals(listOf(5L), deleted)
    }

    @Test
    fun aChangedReplyCountDoesNotResurfaceACommentWaitingForUndo() {
        val viewModel = viewModel()

        viewModel.onAction(ProfileCommentsAction.Delete(comment.copy(replyCount = 1)))
        assertEquals(0, viewModel.uiState.value.rows.size)
        viewModel.onAction(ProfileCommentsAction.Resolve(viewModel.uiState.value.removals.single().notice.id, true))

        assertEquals(comment, viewModel.uiState.value.rows.single().comment)
        assertEquals(emptyList<Long>(), deleted)
        store.clear()
    }

    @Test
    fun annulerKeepsTheCommentAndSendsNothing() {
        val viewModel = viewModel()

        viewModel.onAction(ProfileCommentsAction.Delete(comment))
        viewModel.onAction(ProfileCommentsAction.Resolve(viewModel.uiState.value.removals.single().notice.id, true))
        store.clear()

        assertEquals(1, viewModel.uiState.value.rows.size)
        assertEquals(emptyList<Long>(), deleted)
    }
}
