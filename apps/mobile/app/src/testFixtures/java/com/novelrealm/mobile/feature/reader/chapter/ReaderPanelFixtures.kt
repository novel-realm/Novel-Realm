package com.novelrealm.mobile.feature.reader.chapter

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.quote.collection.QuoteCollectionViewModel
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteViewModel
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** A reader that leads nowhere, whose drawer of quotes is [attachments]. */
fun readerNavigation(attachments: AttachmentPanel = { _, _ -> }) = ReaderNavigation(onBack = {},
    palette = ReactionPalette(), onShareQuote = {}, attachments = attachments, onOpenChapter = {})

/** Provides the panels over the text of the chapter [chapterId], each over fakes, and returns their anchors. */
fun ScreenshotRule.provideThePanels(
    chapterId: Long,
    quoteApi: FakeQuoteApi = FakeQuoteApi(),
    comments: List<ChapterCommentResponse> = emptyList(),
    thread: List<PassageCommentResponse> = emptyList(),
): AnchorRepository {
    val scope = CoroutineScope(Dispatchers.Main)
    val composer = DiscussionComposerStore(
        userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
        GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(false) } }),
        scope,
        signedInGifFavorites(),
    )

    val updates = DiscussionUpdatesRepository(chapterLiveRepository(scope = scope), notificationRepository())
    val anchors = AnchorRepository(FakeAnnotationAnchorApi(), UnconfinedTestDispatcher())
    val quotes = QuoteRepository(quoteApi, unusedApi())
    val passages = PassageRepository(FakePassageActivityApi(), FakePassageCommentApi().apply { onThread = { thread } })
    val discussion = CommentRepository(
        FakeChapterCommentApi().apply { onList = { _, _ -> chapterCommentPage(comments) } },
        FakeChapterCommentFeedbackApi())

    provide(ChapterQuoteViewModel::class.java, ChapterQuoteViewModel(chapterId, quotes, anchors))
    provide(QuoteCollectionViewModel::class.java, QuoteCollectionViewModel(quotes))
    provide(PassageSocialViewModel::class.java,
        PassageSocialViewModel(chapterId, passages, updates, composer, anchors))
    provide(ChapterCommentsViewModel::class.java,
        ChapterCommentsViewModel(chapterId, discussion, updates, composer))

    return anchors
}
