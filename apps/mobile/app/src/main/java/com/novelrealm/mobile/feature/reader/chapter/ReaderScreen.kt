package com.novelrealm.mobile.feature.reader.chapter

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.backstack.KeyedPanels
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.core.ui.readertext.readerBlocks
import com.novelrealm.mobile.feature.reader.comment.composer.CommentComposerPanel
import com.novelrealm.mobile.feature.reader.overlay.ReaderPageArea
import com.novelrealm.mobile.feature.reader.overlay.barsShown
import com.novelrealm.mobile.feature.reader.overlay.readerEscape
import com.novelrealm.mobile.feature.reader.page.ChapterKeys
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.page.PassageFocus
import com.novelrealm.mobile.feature.reader.page.ReaderAdjacentLoading
import com.novelrealm.mobile.feature.reader.page.ReaderBackBar
import com.novelrealm.mobile.feature.reader.page.ReaderBarsContent
import com.novelrealm.mobile.feature.reader.page.ReaderBottomBar
import com.novelrealm.mobile.feature.reader.page.ReaderEmptyFooter
import com.novelrealm.mobile.feature.reader.page.ReaderLoading
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.ReaderTopBar
import com.novelrealm.mobile.feature.reader.page.rememberReaderScreenState
import com.novelrealm.mobile.feature.reader.passage.thread.PassageOverlay
import com.novelrealm.mobile.feature.reader.passage.thread.PassageOverlayPanel
import com.novelrealm.mobile.feature.reader.quote.card.QuoteCardPanel
import com.novelrealm.mobile.feature.reader.quote.collection.QuoteCollectionPanel
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.QuoteChapter
import com.novelrealm.mobile.feature.reader.quote.creation.QuotePanel
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.quote.toolbar.QuoteSelectionPanel
import com.novelrealm.mobile.feature.reader.readtime.onEachTouch
import com.novelrealm.mobile.feature.reader.settings.resetPreference
import com.novelrealm.mobile.feature.reader.style.ReaderSettingsSheet
import com.novelrealm.mobile.feature.reader.style.ReaderStyle
import com.novelrealm.mobile.feature.reader.style.rememberReaderStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val FULL_PERCENT = 100
private const val QUOTE_UNDO_MILLIS = 5_000L

@Composable
fun ReaderScreen(
    navigation: ReaderNavigation,
    modifier: Modifier = Modifier,
    viewModel: ReaderViewModel = viewModel(factory = ReaderViewModel.Factory),
    appearance: NrAppearance = materialAppearance(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    KeyedPanels(uiState.socialChapterId) {
        appearance.ReaderContent(
            uiState = uiState,
            navigation = navigation,
            onAction = { action ->
                when (action) {
                    ReaderAction.Back -> navigation.onBack()
                    is ReaderAction.CreateCard -> navigation.onCreateCard(action.source)
                    is ReaderAction.OpenCard -> navigation.onOpenCard(action.card)
                    is ReaderAction.ShareQuote -> navigation.onShareQuote(action.source)
                    is ReaderAction.OpenUser -> navigation.onOpenUser(action.userId)
                    ReaderAction.SendTo -> uiState.chapterShare()?.let(navigation.onSendTo)
                        ?: uiState.chapter?.let { viewModel.onAction(ReaderAction.CommunityPending) }
                    is ReaderAction.OpenNovel -> navigation.onOpenNovel(action.novelId)
                    is ReaderAction.OpenChapter -> navigation.onOpenChapter(action.chapter)
                    is ReaderAction.OpenWebView -> navigation.onOpenWebView(action.url)
                    else -> viewModel.onAction(action)
                }
            },
            modifier = modifier,
        )
    }
}

/**
 * The reader: its page goes by the chapter of the phone's database, which shows at once, and its community by the
 * server's id of the chapter, which arrives once the server knows the chapter, the page staying where it is.
 */
@Composable
internal fun NrAppearance.ReaderContent(
    uiState: ReaderUiState,
    navigation: ReaderNavigation,
    onAction: (ReaderAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chapter = uiState.chapter
    val blocks = remember(chapter?.content) { chapter?.content?.let(::readerBlocks).orEmpty() }
    val pageKey = chapter?.id ?: NO_CHAPTER_ID
    val chapterId = uiState.socialChapterId
    val focus = remember(pageKey, uiState.requestedBlock) {
        PassageFocus(uiState.requestedBlock, uiState.discussionComment)
    }

    QuotePanel(QuoteChapter(chapterId, blocks, uiState.language)) { quote ->
        val screen = rememberReaderScreenState(ChapterKeys(pageKey, chapterId), quote, focus, navigation.palette)
        val scope = rememberCoroutineScope()

        Box(modifier) {
            ReaderSurface(uiState, screen) { action -> screen.act(action, scope, onAction) }
            QuoteCollectionPanel(screen, navigation.attachments, onAction)
        }
    }
}

/** Handles on the screen the actions that only move the page or its chrome, and sends the others to [onAction]. */
private fun ReaderScreenState.act(action: ReaderAction, scope: CoroutineScope, onAction: (ReaderAction) -> Unit) {
    when (action) {
        ReaderAction.ToggleSettings -> chrome.toggleSettings()
        ReaderAction.CloseSettings -> chrome.closeSettings()
        ReaderAction.OpenQuotes -> chrome.openQuotes()
        is ReaderAction.Quote -> quote.selectParagraph(action.blockIndex)
        is ReaderAction.Seek -> scope.launch { seek(action.fraction) }
        else -> onAction(action)
    }
}

@Composable
private fun NrAppearance.ReaderSurface(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    onAction: (ReaderAction) -> Unit,
) {
    val style = rememberReaderStyle(uiState.preferences, this)

    ReaderEffect(uiState, screen, onAction, dark)
    Box(Modifier.fillMaxSize().readerEscape(screen).onEachTouch { onAction(ReaderAction.Moved) }) {
        ReaderFrame(uiState, screen, style, onAction)

        if (uiState.chapter != null) ReaderOverlayPanel(uiState, screen, onAction, style)

        if (uiState.loadingAdjacent) style.appearance.ReaderAdjacentLoading()
    }
}

@Composable
private fun ReaderFrame(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    style: ReaderStyle,
    onAction: (ReaderAction) -> Unit,
) {
    val failure = uiState.failure?.let { failureMessage(it, onAction) }
    val phase = readerPhase(uiState, failure)
    val visible = screen.barsShown
    val bars = ReaderBarsContent(uiState.novel?.title ?: uiState.chapter?.displayTitle?.resolve().orEmpty(),
        chapterSubtitle(uiState), uiState.isBookmarked, uiState.hasPrevious, uiState.hasNext,
        MaterialTheme.colorScheme.surface, uiState.pageUrl, uiState.novel?.id)
    val saved = if (uiState.isRead) FULL_PERCENT else 0
    val bottomVisible = visible && !screen.chrome.pageCovered
    val frame = NrFrame.Immersive(
        background = style.background,
        foreground = style.foreground,
        topBar = {
            if (phase == NrPhase.Content) style.appearance.ReaderTopBar(visible, bars, onAction)
            else style.appearance.ReaderBackBar(bars.surface) { onAction(ReaderAction.Back) }
        },
        bottomBar = {
            if (phase == NrPhase.Content) {
                style.appearance.ReaderBottomBar(bottomVisible, bars, { screen.chapterPercent(saved) }, onAction)
            } else if (phase is NrPhase.Empty) {
                style.appearance.ReaderEmptyFooter(uiState.hasNext) { onAction(ReaderAction.OpenNext) }
            }
        },
    )

    val feedback = NrScreenFeedback(if (phase is NrPhase.Loading) NrPhase.Content else phase,
        banner = failure.takeIf { phase == NrPhase.Content }, notices = readerNotices(uiState, screen.quote, onAction),
        bottomObstruction = with(LocalDensity.current) { screen.visibleCardHeight.toDp() },
        appearance = style.appearance)
    NrScreen(frame, feedback) { style.appearance.ReaderFrameContent(uiState, screen, style, onAction) }
}

@Composable
private fun NrAppearance.ReaderFrameContent(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    style: ReaderStyle,
    onAction: (ReaderAction) -> Unit,
) {
    val appearance = this

    if (uiState.isLoading) {
        ReaderLoading(owner = appearance)

        return
    }

    val pageState = if (screen.chrome.pageCovered) Lifecycle.State.STARTED else Lifecycle.State.RESUMED
    CompositionLocalProvider(
        LocalLifecycleOwner provides rememberLifecycleOwner(maxLifecycle = pageState),
        LocalContentColor provides style.foreground,
    ) {
        appearance.ReaderPageArea(uiState, screen, style, onAction)
    }

    if (screen.quote.presented) {
        QuoteSelectionPanel(screen, uiState.community.community == Community.READY, style)
    }
}

private fun readerNotices(uiState: ReaderUiState, quote: QuoteSelectionState,
    onAction: (ReaderAction) -> Unit): NrNoticeQueue {
    val entries = uiState.notices.map { NrNotice(it.id.toString(), it.message) }
    val removals = quote.uiState.removals.notices().map { it.copy(timeoutMillis = QUOTE_UNDO_MILLIS) }

    return NrNoticeQueue(removals + entries + listOfNotNull(quote.uiState.failure)) { id, result ->
        val readerId = id.toLongOrNull()

        if (readerId != null) onAction(ReaderAction.DismissNotice(readerId))
        else quote.onAction(ChapterQuoteAction.NoticeEnded(id, result == NrNoticeResult.Performed))
    }
}

@Composable
private fun BoxScope.ReaderOverlayPanel(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    onAction: (ReaderAction) -> Unit,
    style: ReaderStyle,
) {
    val appearance = style.appearance

    if (screen.chrome.settingsOpen) {
        appearance.ReaderSettingsSheet(prefs = uiState.preferences,
            onUpdate = { onAction(ReaderAction.UpdatePreferences(it)) },
            reset = resetPreference(uiState.preferences, uiState.resetId) {
                onAction(uiState.resetId?.let(ReaderAction::UndoReset) ?: ReaderAction.ResetPreferences)
            }, onDismiss = screen.chrome::closeSettings)
    }

    // The comments of the chapter are asked for once its end comes near.
    if (uiState.community.community == Community.READY && screen.discussionNear) CommentComposerPanel(screen = screen)

    PassageOverlayPanel(screen, PassageOverlay(uiState.thread, appearance.motion), onAction)

    QuoteCardPanel(screen, uiState, appearance.motion, onAction)
}

/** The card a message carries for the chapter read; none while its community is not ready. */
internal fun ReaderUiState.chapterShare(): MessageShareResponse? {
    val link = community.link.takeIf { community.community == Community.READY }
    val novelId = link?.serverNovelId ?: return null
    val number = chapter?.chapterNumber?.takeIf { it >= 0 }

    return MessageShareResponse(blockIndex = null, chapterId = socialChapterId,
        chapterNumber = link.serverChapterNumber?.toInt() ?: 0, coverUrl = novel?.cover, novelId = novelId,
        novelTitle = novel?.title.orEmpty(), quoteId = null, quoteText = null, spoiler = false, spoilerHidden = false,
        chapterRef = null, novelRef = null, chapterTitle = chapter?.title,
        chapterUnnumbered = number == null, chapterSourceNumber = number?.toBigDecimal())
}

/** The number of the chapter read and its rank among its novel's chapters, as the bars show them. */
@Composable
private fun chapterSubtitle(uiState: ReaderUiState): String {
    val number = uiState.chapter?.chapterNumber ?: return ""
    val viewer = uiState.viewer?.takeIf { it.count > 0 }

    return when {
        viewer != null && (number < 0 || viewer.rank.toDouble() == number) ->
            stringResource(R.string.reader_chapter_position_label, viewer.rank, viewer.count)
        number >= 0 -> stringResource(R.string.common_chapter_number, formatChapterNumber(number))
        else -> ""
    }
}
