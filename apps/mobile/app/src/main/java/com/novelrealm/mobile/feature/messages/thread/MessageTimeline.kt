package com.novelrealm.mobile.feature.messages.thread

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.jumptolatest.NrJumpToLatest
import com.novelrealm.mobile.core.designsystem.keyboard.revealedBy
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.feature.messages.bubble.BubbleEvents
import com.novelrealm.mobile.feature.messages.bubble.BubbleItem
import com.novelrealm.mobile.feature.messages.bubble.MessageBubble
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import kotlinx.coroutines.launch

/** The items and what the screen around them lends: the start card at the top of the history. */
internal data class TimelineSlots(val start: @Composable () -> Unit)

/** The conversation, newest at the bottom right above the field, older pages loading as the reader scrolls up. */
@Composable
internal fun MessageTimeline(state: ConversationUiState, events: BubbleEvents, slots: TimelineSlots,
    modifier: Modifier = Modifier) {
    val chat = state.chat
    val list = rememberLazyListState()
    val day = rememberLocalDay()
    val items = remember(state.visibleMessages, state.pending, state.author, state.typing, state.before, chat) {
        timelineItems(state.timelineInput(), day.zone)
    }

    var flashing by remember { mutableStateOf<Long?>(null) }
    val arrivals = timelineArrivals(list, state)
    val context = remember(state, events, day, flashing, arrivals.liveId) {
        TimelineRowContext(state, events, day, flashing, arrivals.liveId)
    }

    val newest = items.firstOrNull { it is TimelineItem.Message }?.key
    val arrival = followLatest(list, items, newest, state)

    VisibleReceipts(list, state, events.send)
    JumpToReply(list, items, state.jumpTo) { id ->
        flashing = id
        events.send(ConversationAction.Jumped)
    }

    LoadMoreEffect(list) { if (state.before != null && !state.loadingOlder && !state.olderFailed) {
        events.send(ConversationAction.Older)
    } }

    Box(modifier.fillMaxWidth()) {
        // Reversed, the list still packs a short history at the top, under its start card, as Instagram does.
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = NrSpace.sm), reverseLayout = true,
            verticalArrangement = Arrangement.Top) {
            items(items, key = { it.key }) { item ->
                TimelineRow(item, context, slots, arrival.takeIf { item.key == newest })
            }
        }

        LatestButton(list, arrivals.count, Modifier.align(Alignment.BottomCenter).padding(bottom = NrSpace.sm))
    }
}

private val TimelineItem.Message.spacing get() =
    if (newCluster) NrSpace.sm + NrSpace.hair else NrSpace.hair

/** What every row of the timeline reads beside its item. */
internal data class TimelineRowContext(val state: ConversationUiState, val events: BubbleEvents, val day: LocalDay,
    val flashing: Long?, val liveId: Long?)

@Composable
private fun LazyItemScope.TimelineRow(item: TimelineItem, context: TimelineRowContext, slots: TimelineSlots,
    arrival: (() -> Float)?) {
    val state = context.state
    val chat = state.chat ?: return
    val motion = materialAppearance().motion
    val row = Modifier.animateItem(fadeInSpec = if (item is TimelineItem.Message) null else motion.effect(),
        placementSpec = null, fadeOutSpec = motion.effect())
    val modifier = if (arrival == null) row else row.revealedBy(arrival)

    when (item) {
        is TimelineItem.Message -> MessageBubble(BubbleItem(item.message, item.mine, item.position, chat.member,
            state.canWrite && !state.outgoing, context.day, item.send, state.revealedTime == item.message.id,
            context.flashing == item.message.id, revealed = item.message.id in state.revealed,
            canUnsend = state.canUnsend, canHide = !state.incoming, canRetry = !state.readOnly,
            canRework = state.canWrite && state.draft.blank, canReact = state.canReact,
            outgoing = state.canEditRequest, print = state.printOf(item), live = context.liveId == item.message.id),
            context.events, modifier.padding(top = item.spacing))
        is TimelineItem.Divider -> TimeDivider(item.at, context.day, modifier)
        is TimelineItem.Status -> {
            val status = if (state.readOnly && item.send == SendStatus.Failed)
                item.copy(text = UiText.Resource(R.string.messages_status_unsent), clientId = null) else item
            StatusLine(status, { id -> context.events.send(ConversationAction.Retry(id)) }, modifier)
        }
        TimelineItem.Typing -> TypingBubble(chat.member.pseudo, modifier)
        TimelineItem.Older -> OlderLoader(state, { context.events.send(ConversationAction.Older) }, modifier)
        TimelineItem.Start -> Box(modifier) { slots.start() }
    }
}

private fun ConversationUiState.printOf(item: TimelineItem.Message) =
    pending.firstOrNull { it.key == item.key }?.draft?.print

private fun ConversationUiState.timelineInput(): TimelineInput {
    val chat = chat
    val confirmed = messages.mapNotNull { it.clientId }.toSet()
    val sending = pending.filterNot { it.clientId in confirmed }
    val bubbles = sending.map { it.bubble(chat?.id ?: 0, author?.id ?: 0) }
    val sends = sending.associate { entry ->
        entry.key to when {
            entry.failed -> SendStatus.Failed
            entry.waiting -> SendStatus.Waiting
            else -> SendStatus.Sending
        }
    }

    return TimelineInput(visibleMessages + bubbles, chat?.member?.id ?: 0, sends, typing, before != null)
}

private data class TimelineArrivals(val count: Int, val liveId: Long?)

/** Away from the end the jump button announces the count. Returning to those messages must not announce them again. */
@Composable
private fun timelineArrivals(list: LazyListState, state: ConversationUiState): TimelineArrivals {
    val chat = state.chat ?: return TimelineArrivals(0, null)
    val last = state.messages.lastOrNull()
    val latest = last?.id ?: 0
    var reached by rememberSaveable(chat.id) { mutableLongStateOf(latest) }
    var newest by remember(chat.id) { mutableLongStateOf(latest) }
    val atEnd = !list.canScrollBackward
    val live = remember(chat.id, latest, atEnd, state.ready) {
        latest.takeIf { state.ready && atEnd && it > newest && last?.senderId == chat.member.id }
    }

    SideEffect(atEnd, latest) {
        newest = maxOf(newest, latest)

        if (atEnd) reached = latest
    }

    val count = state.messages.count { it.id > reached && it.senderId == chat.member.id }

    return TimelineArrivals(count, live)
}

@Composable
private fun LatestButton(list: LazyListState, fresh: Int, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val motion = materialAppearance().motion

    NrJumpToLatest(fresh, list.canScrollBackward, {
        scope.launch { if (motion == NrMotion.Full) list.animateScrollToItem(0) else list.scrollToItem(0) }
    }, modifier)
}

/** At the newest end the list follows what arrives; scrolled up it stays, and your own sends bring it back. */
@Composable
private fun followLatest(list: LazyListState, items: List<TimelineItem>, newest: String?,
    state: ConversationUiState): () -> Float {
    val peerId = state.chat?.member?.id
    val newestMine = state.visibleMessages.lastOrNull()?.senderId != peerId || state.pending.isNotEmpty()
    var previous by rememberSaveable { mutableStateOf(newest) }
    var following by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(list) {
        snapshotFlow { !list.canScrollBackward to list.isScrollInProgress }.collect { (atEnd, scrolling) ->
            if (atEnd || scrolling) following = atEnd
        }
    }

    LaunchedEffect(newest, state.typing) {
        val arrived = newest != previous && (following || newestMine)

        if (arrived || state.typing && following) list.scrollToItem(0)
        previous = newest
    }

    return rememberArrival(items, newest, previous, following || newestMine)
}

/** Re-anchoring the reversed list resets placement animations. Grow the new row at its final width. */
@Composable
private fun rememberArrival(items: List<TimelineItem>, newest: String?, previous: String?,
    visible: Boolean): () -> Float {
    val motion = materialAppearance().motion
    val reveal = remember(newest) {
        val added = newest != previous && previous != null && items.any { it.key == previous }

        Animatable(if (added && motion.decorated && visible) 0f else 1f)
    }

    LaunchedEffect(reveal, motion) {
        if (reveal.value < 1f) reveal.animateTo(1f, motion.effect())
    }

    return remember(reveal) { { reveal.value } }
}

@Composable
private fun JumpToReply(list: LazyListState, items: List<TimelineItem>, target: Long?, reached: (Long) -> Unit) {
    val done by rememberUpdatedState(reached)

    LaunchedEffect(target) {
        val id = target ?: return@LaunchedEffect
        val index = items.indexOfFirst { it is TimelineItem.Message && it.message.id == id }

        if (index >= 0) list.animateScrollToItem(index)
        done(id)
    }
}

@Composable
private fun VisibleReceipts(list: LazyListState, state: ConversationUiState, send: (ConversationAction) -> Unit) {
    var resumed by remember { mutableStateOf(false) }
    val dispatch by rememberUpdatedState(send)
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }

    LaunchedEffect(list, state.messages, resumed, state.chat?.status) {
        if (!resumed) return@LaunchedEffect

        val incoming = state.messages.filter { it.senderId == state.chat?.member?.id }.associateBy { it.rowKey() }
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
            keys.mapNotNull { incoming[it]?.id }.maxOrNull()?.let { dispatch(ConversationAction.Read(it)) }
        }
    }
}
