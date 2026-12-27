package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsUiState
import com.novelrealm.mobile.feature.reader.comment.discussion.ComposerTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterCommentEditorTest {

    @Test
    fun theTitleSaysWhatTheComposerIsWriting() {
        val edit = ComposerTarget.Edit(chapterComment(id = 1), rootId = null)

        assertEquals(UiText.Resource(R.string.reader_comment_add_label), composerTitle(ComposerTarget.NewThread))
        assertEquals(UiText.Resource(R.string.reader_comment_reply_label, listOf("Carole")),
            composerTitle(ComposerTarget.Reply(rootId = 2, toPseudo = "Carole")))
        assertEquals(UiText.Resource(R.string.reader_comment_reply_thread_label),
            composerTitle(ComposerTarget.Reply(rootId = 2, toPseudo = null)))
        assertEquals(UiText.Resource(R.string.reader_comment_edit_label), composerTitle(edit))
    }

    @Test
    fun thePlaceholderInvitesToWriteWhatTheTargetExpects() {
        val edit = ComposerTarget.Edit(chapterComment(id = 1), rootId = null)

        assertEquals(UiText.Resource(R.string.reader_comment_add_hint), composerPlaceholder(ComposerTarget.NewThread))
        assertEquals(UiText.Resource(R.string.reader_comment_reply_hint),
            composerPlaceholder(ComposerTarget.Reply(rootId = 2, toPseudo = "Carole")))
        assertEquals(UiText.Resource(R.string.reader_comment_edit_hint), composerPlaceholder(edit))
    }

    @Test
    fun aReplyOrAnEditIsRecalledAboveTheFieldButANewThreadIsNot() {
        val edit = ComposerTarget.Edit(chapterComment(id = 1, body = "Premier jet"), rootId = null)

        assertNull(composerContext(ComposerTarget.NewThread))
        assertEquals(UiText.Resource(R.string.reader_comment_reply_label, listOf("Carole")),
            composerContext(ComposerTarget.Reply(rootId = 2, toPseudo = "Carole"))?.title)
        assertEquals(UiText.Resource(R.string.reader_comment_edit_label), composerContext(edit)?.title)
        assertNull(composerContext(edit)?.snippet)
    }

    @Test
    fun aReplyRecallsTheMessageItAnswersRootOrReply() {
        val reply = chapterComment(id = 3, body = "La réponse")
        val root = chapterComment(id = 2, body = "Le fil").copy(replies = listOf(reply))
        val state = ChapterCommentsUiState(threads = listOf(root))

        assertEquals("Le fil",
            state.copy(target = ComposerTarget.Reply(rootId = 2, toPseudo = "Carole")).replySnippet())
        assertEquals("La réponse",
            state.copy(target = ComposerTarget.Reply(rootId = 2, toPseudo = "Carole", toCommentId = 3)).replySnippet())
        assertEquals("La réponse", composerContext(ComposerTarget.Reply(2, "Carole", 3), "La réponse")?.snippet)
    }

    @Test
    fun aNewThreadOrAGifWithoutTextRecallsNoTextOfItsOwn() {
        val gif = chapterComment(id = 2).copy(gifUrl = "https://gif.test/a.gif")
        val state = ChapterCommentsUiState(threads = listOf(gif))

        assertNull(state.replySnippet())
        assertEquals("GIF", state.copy(target = ComposerTarget.Reply(rootId = 2, toPseudo = null)).replySnippet())
    }
}
