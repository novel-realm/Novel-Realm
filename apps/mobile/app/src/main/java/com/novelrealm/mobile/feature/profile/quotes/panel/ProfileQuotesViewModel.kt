package com.novelrealm.mobile.feature.profile.quotes.panel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.cardprint.thumbnail.QuoteThumbnails
import com.novelrealm.mobile.core.data.cardprint.thumbnail.ThumbnailRequest
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.passage.QUOTES_PER_PAGE
import com.novelrealm.mobile.core.data.passage.QuoteFilter
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.isLastPage
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import com.novelrealm.mobile.feature.profile.paging.ProfileSlice
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteCommand
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteEdits
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteGrid
import com.novelrealm.mobile.feature.profile.quotes.grid.QuotePrints
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteSpoilers
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The quotes of a profile as cards. The owner sees every saved quote and those published; a visitor sees the published
 * ones, the pinned one first, a card like the others. Each card prints when its tile shows and is forgotten when it
 * leaves. The owner's changes go through [QuoteEdits] and [QuoteSpoilers], which show them at once.
 */
class ProfileQuotesViewModel(
    handle: SavedStateHandle,
    private val content: ProfileContentRepository,
    private val quotes: QuoteRepository,
    private val media: CardMediaRepository,
) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val thumbnails = QuoteThumbnails.create(media, "id/${member.memberId}".takeIf { member.owner })
    private val all = ProfilePager(viewModelScope, QuoteTile::id, QUOTES_PER_PAGE, ::savedQuotes)
    private val published = ProfilePager(viewModelScope, QuoteTile::id, fetch = ::publishedQuotes)
    private val local = MutableStateFlow(ProfileQuotesUiState(member.owner,
        if (member.owner) QuoteSegment.All else QuoteSegment.Published))
    private val grid = QuoteGrid(local, { change -> local.update(change) }, all, published)
    private val edits = QuoteEdits(viewModelScope, content, quotes, grid, member.preview)
    private val spoilers = QuoteSpoilers(viewModelScope, quotes, grid)
    private val prints = QuotePrints(viewModelScope, thumbnails, grid, member.pseudo, member.owner)
    private var publishedLoaded = false
    private val shown get() = if (local.value.segment == QuoteSegment.All) all else published

    val uiState: StateFlow<ProfileQuotesUiState> = combine(local, all.page, published.page) { state, saved, shown ->
        state.copy(page = if (state.segment == QuoteSegment.All) saved else shown)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, local.value)

    init {
        load(true)
        edits.pinned(member.pinnedPostId)

        if (member.owner) edits.follow(prints::reprint) else viewModelScope.launch {
            content.changes.filterIsInstance<PostChange.Visibility>().collect { change ->
                if (change.authorId != member.memberId || change.kind != SocialPostKind.QUOTE) return@collect
                published.visibility(change.id, change.hidden)

                if (edits.pinnedPost == change.id) edits.pinned(change.id, refresh = true)
            }
        }
    }

    fun onAction(action: ProfileQuotesAction) {
        when (action) {
            is ProfileQuotesAction.Load -> load(action.first)
            ProfileQuotesAction.Returned -> shown.refresh()
            is ProfileQuotesAction.SelectSegment -> select(action.segment)
            is ProfileQuotesAction.Print -> prints.print(action)
            is ProfileQuotesAction.Forget -> prints.forget(cardKey(action.tile, action.pinned))
            is ProfileQuotesAction.Toggle -> toggle(action.tile)
            ProfileQuotesAction.ClearSelection -> local.update { it.copy(selection = emptySet()) }
            ProfileQuotesAction.Withdraw, ProfileQuotesAction.Delete, is ProfileQuotesAction.Resolve,
            is ProfileQuotesAction.PinnedChanged -> edits.perform(action, uiState.value.selected)
            is ProfileQuotesAction.Reveal -> reveal(action.tile)
            ProfileQuotesAction.MessageShown -> local.update { it.copy(message = null) }
            is ProfileQuotesAction.Command -> command(action)
            ProfileQuotesAction.ShareStarted -> local.update { it.copy(send = null) }
            is ProfileQuotesAction.Open -> Unit
        }
    }

    /** Publish leaves for the composer and Send in a message opens the root's sheet. */
    private fun command(action: ProfileQuotesAction.Command) {
        if (!member.owner) return

        val tile = action.tile

        when (action.command) {
            QuoteCommand.Pin -> edits.pin(tile)
            QuoteCommand.Unpin -> edits.unpin()
            QuoteCommand.Withdraw -> edits.withdraw(listOf(tile))
            QuoteCommand.Share -> share(tile)
            QuoteCommand.Select -> local.update { it.copy(selection = setOf(tile.key)) }
            QuoteCommand.Delete -> edits.remove(listOf(tile))
            QuoteCommand.MarkSpoiler -> spoilers.mark(tile, true)
            QuoteCommand.UnmarkSpoiler -> spoilers.mark(tile, false)
            QuoteCommand.Publish, QuoteCommand.Send -> Unit
        }
    }

    private fun load(first: Boolean) {
        if (local.value.segment == QuoteSegment.Published) publishedLoaded = true

        if (first) local.update { it.copy(selection = emptySet()) }

        shown.load(first)
    }

    private fun select(segment: QuoteSegment) {
        local.update { it.copy(segment = segment, selection = emptySet()) }

        if (segment == QuoteSegment.Published && !publishedLoaded) load(true)
    }

    private suspend fun savedQuotes(cursor: String?): ApiResult<ProfileSlice<QuoteTile>> {
        val page = cursor?.toIntOrNull() ?: 0

        return quotes.list(QuoteFilter(), page).map {
            ListSlice(it.content.map(QuoteTile::of), (page + 1).toString().takeUnless { _ -> it.isLastPage })
        }
    }

    private suspend fun publishedQuotes(cursor: String?): ApiResult<ProfileSlice<QuoteTile>> =
        content.posts(member.memberId, listOf(SocialPostKind.QUOTE), cursor, member.preview)
            .map { ListSlice(it.items.map(QuoteTile::of), it.nextCursor) }

    private fun toggle(tile: QuoteTile) {
        if (!member.owner) return

        local.update {
            it.copy(selection = if (tile.key in it.selection) it.selection - tile.key else it.selection + tile.key)
        }
    }

    /** Shares the card as the gallery does: printed whole, in the format the owner chose, with its caption. */
    private fun share(tile: QuoteTile) {
        viewModelScope.launch {
            val request = ThumbnailRequest(tile.passage, 0, member.pseudo, tile.quoteId)
            val send = try {
                thumbnails.shipment(request)?.let { media.share(it) }
            } catch (_: IOException) {
                null
            }

            local.update {
                val message = UiText.Resource(R.string.profile_quote_share_failed).takeIf { send == null }
                it.copy(send = send, message = message ?: it.message)
            }
        }
    }

    /**
     * A quote marked as a spoiler shows on a tap; one past the viewer's progress asks the server for its text, and
     * shows it as it arrives even when it is marked too.
     */
    private fun reveal(tile: QuoteTile) {
        local.update { it.copy(unveiled = it.unveiled + tile.revealKey) }

        if (!tile.spoilerHidden) return

        published.reveal(tile.id, QuoteTile::withRevealedContent) {
            when (val result = content.revealPost(tile.id)) {
                is ApiResult.Error -> result
                is ApiResult.Success -> {
                    val shown = QuoteTile.of(result.data)

                    local.update { it.revealed(tile, shown) }
                    ApiResult.Success(shown)
                }
            }
        }
    }

    companion object {
        internal fun factory(member: ProfileTabKey) = viewModelFactory {
            initializer {
                val container = appContainer()
                ProfileQuotesViewModel(member.savedIn(createSavedStateHandle()), container.profileContentRepository,
                    container.quoteRepository, container.cardMediaRepository)
            }
        }
    }
}

/** The actions of the grid that go through [QuoteEdits]; [selected] are the quotes a selection acts on. */
private fun QuoteEdits.perform(action: ProfileQuotesAction, selected: List<QuoteTile>) {
    when (action) {
        ProfileQuotesAction.Withdraw -> withdraw(selected)
        ProfileQuotesAction.Delete -> remove(selected)
        is ProfileQuotesAction.Resolve -> resolve(action.noticeId, action.undo)
        is ProfileQuotesAction.PinnedChanged -> pinned(action.postId)
        else -> Unit
    }
}
