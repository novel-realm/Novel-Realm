package com.novelrealm.mobile.feature.messages.conversation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.designsystem.keyboard.drawerKeyboardPadding
import com.novelrealm.mobile.core.designsystem.keyboard.rememberDrawerKeyboard
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerPanel
import com.novelrealm.mobile.core.ui.lifecycle.ArrivalEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.feature.messages.bubble.BubbleEvents
import com.novelrealm.mobile.feature.messages.chrome.messageFeedback
import com.novelrealm.mobile.feature.messages.draft.ComposerEvents
import com.novelrealm.mobile.feature.messages.draft.MessageComposer
import com.novelrealm.mobile.feature.messages.draft.MessageInput
import com.novelrealm.mobile.feature.messages.entry.ConversationRemoval
import com.novelrealm.mobile.feature.messages.entry.MessageSessionAction
import com.novelrealm.mobile.feature.messages.entry.MessageSessionViewModel
import com.novelrealm.mobile.feature.messages.entry.messageSession
import com.novelrealm.mobile.feature.messages.info.ConversationOverlay
import com.novelrealm.mobile.feature.messages.info.ConversationSheets
import com.novelrealm.mobile.feature.messages.info.rememberCopy
import com.novelrealm.mobile.feature.messages.info.rememberOverlayState
import com.novelrealm.mobile.feature.messages.requests.RequestFooter
import com.novelrealm.mobile.feature.messages.requests.RequestFooterEvents
import com.novelrealm.mobile.feature.messages.sharing.withLibrary
import com.novelrealm.mobile.feature.messages.start.ClosedFooter
import com.novelrealm.mobile.feature.messages.start.ConversationStartCard
import com.novelrealm.mobile.feature.messages.start.OutgoingFooter
import com.novelrealm.mobile.feature.messages.start.ReadOnlyFooter
import com.novelrealm.mobile.feature.messages.start.RequestNotice
import com.novelrealm.mobile.feature.messages.start.StartCardSpec
import com.novelrealm.mobile.feature.messages.thread.MessageTimeline
import com.novelrealm.mobile.feature.messages.thread.TimelineSlots

@Composable
internal fun ConversationScreen(navigation: ConversationNavigation, modifier: Modifier = Modifier,
    viewModel: ConversationViewModel = viewModel(factory = ConversationViewModel.Factory),
    session: MessageSessionViewModel = messageSession()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val online = networkAvailable()

    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(ConversationAction.Start)
        onPauseOrDispose { viewModel.onAction(ConversationAction.Stop) }
    }

    SideEffect(online) { if (online) viewModel.onAction(ConversationAction.Refresh) }
    ArrivalEffect(navigation.message, state.chat != null && !state.loading) {
        viewModel.onAction(ConversationAction.JumpToReply(it))
    }

    MoveWhenResumed(state.exit != null) { state.exit?.let { leave(it, state, session, navigation.onBack) } }
    MoveWhenResumed(state.anchor != null) {
        state.anchor?.let {
            viewModel.onAction(ConversationAction.AnchorOpened)
            navigation.onChapter(CommunityChapter(CommunityNovel(it.novelId, it.novelRef), it.chapterId, it.chapterRef,
                block = it.blockIndex, anchor = StoredAnchor.of(it).encode()))
        }
    }

    LifecycleResumeEffect(state.chat?.id) {
        val id = state.chat?.id
        id?.let(navigation.onRead)
        onPauseOrDispose { id?.let(navigation.onLeave) }
    }

    val cards = navigation.cards.withLibrary(viewModel.library)

    Box(modifier) {
        ConversationContent(state, navigation.copy(cards = cards)) { action ->
            if (action is ConversationAction.Read && state.incoming) {
                state.chat?.let { navigation.onRequestViewed(it.id, action.id) }
            }

            viewModel.onAction(action)
        }
    }
}

/** Deletions and refusals wait for the mailbox undo period. A confirmed block has already taken effect. */
private fun leave(exit: ConversationExit, state: ConversationUiState, session: MessageSessionViewModel,
    back: () -> Unit) {
    val pending = state.chat?.let { exit.pendingRemoval(it.id) }

    pending?.let { session.onAction(MessageSessionAction.Remove(it)) }

    back()
}

internal fun ConversationExit.pendingRemoval(id: Long): ConversationRemoval? = when (this) {
    ConversationExit.Delete -> ConversationRemoval(id, refuse = false)
    ConversationExit.Refuse -> ConversationRemoval(id, refuse = true)
    ConversationExit.Blocked -> null
}

@Composable
internal fun ConversationContent(state: ConversationUiState, nav: ConversationNavigation,
    send: (ConversationAction) -> Unit) {
    val overlay = rememberOverlayState()
    val focus = remember { FocusRequester() }
    val copy = rememberCopy()
    val hearts = GifFavoriteHearts(state.gifFavorites) { send(ConversationAction.ToggleGifFavorite(it)) }
    val events = BubbleEvents(send, nav, { overlay.open(ConversationOverlay.Emoji(it.id)) },
        { overlay.open(ConversationOverlay.Reactors(it.id)) }, copy, hearts)
    val composer = ComposerEvents(send, nav.cards, { overlay.open(ConversationOverlay.Share(MessageKind.CHAPTER)) }) {
        overlay.open(ConversationOverlay.Attach)
    }

    val acknowledge by rememberUpdatedState(send)

    val attaching = overlay.current == ConversationOverlay.Attach || overlay.current is ConversationOverlay.Share
    val input = MessageInput(focus, rememberDrawerKeyboard(state.canWrite, attaching))
    val focusEditor = state.focusField && state.canWrite && LocalWindowInfo.current.isWindowFocused

    FocusWhenResumed(focus, asked = focusEditor) {
        acknowledge(ConversationAction.FieldFocused)
    }

    Box(Modifier.fillMaxSize()) {
        val bars = ConversationBars(composer, input, { overlay.open(ConversationOverlay.Info) },
            { overlay.open(ConversationOverlay.Block) })

        ConversationFrame(state, events, bars)

        if (state.canWrite && overlay.current == ConversationOverlay.Gif) {
            BackHandler { overlay.close() }
            GifPickerPanel(state.picker, { send(ConversationAction.Picker(it)) },
                { send(ConversationAction.Gif(it)); overlay.close() }, { overlay.close() })
        }
    }

    ConversationSheets(state, overlay, events)
}

/** What the frame lends its bars: the composer's events and focus, and the way to the info sheet. */
private data class ConversationBars(val composer: ComposerEvents, val input: MessageInput, val info: () -> Unit,
    val block: () -> Unit)

@Composable
private fun ConversationFrame(state: ConversationUiState, events: BubbleEvents, bars: ConversationBars) {
    val chat = state.chat
    val feedback = messageFeedback(state.loading && chat == null, state.error, chat != null || state.closedToYou) {
        events.send(ConversationAction.Refresh)
    }

    val queue = NrNoticeQueue(state.noticeItems()) { id, result ->
        events.send(ConversationAction.ResolveNotice(id, result))
    }

    val frame = NrFrame.Detail(conversationTopBar(state, events.nav), bottomBar = { BottomBar(state, events, bars) })

    NrScreen(frame, feedback.copy(notices = queue), Modifier.drawerKeyboardPadding(bars.input.drawerInset)) { pad ->
        ConversationContent(state, events, bars, pad)
    }
}

private fun ConversationUiState.noticeItems(): List<NrNotice> = notices.map { it.notice } + removals.notices()

@Composable
private fun conversationTopBar(state: ConversationUiState, nav: ConversationNavigation): NrTopBarSpec? {
    if (state.chat != null) return null

    return NrTopBarSpec(state.profile?.member?.pseudo ?: stringResource(R.string.messages_conversation_title),
        nav.onBack)
}

@Composable
private fun ConversationContent(state: ConversationUiState, events: BubbleEvents, bars: ConversationBars,
    pad: PaddingValues) {
    val chat = state.chat ?: return

    Column(Modifier.fillMaxSize().padding(pad)) {
        ConversationHeader(chat, state.typing, events.nav, bars.info)
        MessageTimeline(state, events, TimelineSlots { StartCard(state, events) }, Modifier.weight(1f))
    }
}

@Composable
private fun StartCard(state: ConversationUiState, events: BubbleEvents) {
    val chat = state.chat?.takeUnless { state.readOnly } ?: return

    ConversationStartCard(StartCardSpec(chat.member, state.profile, state.common),
        { events.nav.onMember(chat.member.id) })
}

@Composable
private fun BottomBar(state: ConversationUiState, events: BubbleEvents, bars: ConversationBars) {
    val peer = state.chat?.member?.pseudo ?: state.profile?.member?.pseudo ?: return
    val readOnlyNotice = state.readOnlyNotice

    when {
        state.incoming -> RequestFooter(state, RequestFooterEvents(
            { events.send(ConversationAction.Decide(it)) }, bars.block))
        readOnlyNotice != null -> ReadOnlyFooter(readOnlyNotice)
        state.closedToYou -> ClosedFooter(peer)
        state.outgoing && !state.canWrite -> OutgoingFooter(peer)
        state.canWrite -> Column {
            if (state.firstRequest) RequestNotice(peer)
            MessageComposer(state, bars.composer, bars.input, events.nav.palette)
        }
    }
}
