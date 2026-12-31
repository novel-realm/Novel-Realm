package com.novelrealm.mobile.feature.forge.editor

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.keep.CardSending
import com.novelrealm.mobile.feature.forge.keep.DraftKeeper
import com.novelrealm.mobile.feature.forge.keep.ForgeHost
import com.novelrealm.mobile.feature.forge.keep.StyleKeeper
import com.novelrealm.mobile.feature.forge.press.StagePainter
import com.novelrealm.mobile.feature.forge.press.StagePress
import com.novelrealm.mobile.feature.forge.tile.TilePress
import com.novelrealm.mobile.feature.forge.view.ForgeView
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DRAFT = "draft"
private const val VIEW = "view"

internal class ForgeViewModel(
    private val saved: SavedStateHandle,
    private val cardStore: CardStore,
    private val cardPrints: CardPrints,
    cardStyles: CardStyles,
) : ViewModel() {
    private val route = saved.toRoute<ForgeRoute>()
    private val passage = bookRefJson.decodeFromString<CardPassage>(route.passage)
    private val press = StagePress(cardPrints, passage)
    private val state = MutableStateFlow(
        ForgeUiState(passage, TilePress(press), saved.read<ForgeView>(VIEW) ?: ForgeView()),
    )

    val uiState: StateFlow<ForgeUiState> = state.asStateFlow()

    private val host = ForgeHost(viewModelScope, uiState, state::update)
    private val painter = StagePainter(host, press)
    private val styles = StyleKeeper(host, cardStyles, cardStore)
    private val sending = CardSending(host, cardPrints, route.quoteId)
    private val drafts = DraftKeeper(viewModelScope) { cardStore.writeDraft(route.quoteId, passage, it) }

    private val shelf = combine(cardStore.preferences, cardStyles.styles) { kept, styles ->
        ForgeShelf(styles, kept.recent, kept.marked)
    }

    init {
        val restored = saved.read<CardDraft>(DRAFT)

        viewModelScope.launch(press.worker) {
            open(restored)
            shelf.collect { shelf -> state.update { it.copy(shelf = shelf) } }
        }

        viewModelScope.launch(press.worker) { painter.paint() }
    }

    fun onAction(action: ForgeAction) {
        when (action) {
            is ForgeAction.Edit -> edit(action.edit)
            is ForgeAction.Preview -> state.update { it.copy(preview = action.edit) }
            ForgeAction.Settle -> state.value.preview?.let(::edit)
            ForgeAction.Undo -> commit { it.undone() }
            ForgeAction.Redo -> commit { it.redone() }
            is ForgeAction.Show -> show(action.view)
            is ForgeAction.Photo -> action.uri?.let(::import)
            is ForgeAction.Style -> styles.run(action.command)
            is ForgeAction.Notice -> host.answered(action.id, action.result)
            else -> leave(action)
        }
    }

    private fun leave(action: ForgeAction) {
        when (action) {
            ForgeAction.Close -> viewModelScope.launch {
                if (drafts.flush()) state.update { it.copy(exit = ForgeExit()) }
                else host.say(UiText.Resource(R.string.forge_save_failed_message))
            }
            ForgeAction.Save -> save()
            ForgeAction.Pause -> viewModelScope.launch { withContext(NonCancellable) { drafts.flush() } }
            is ForgeAction.Share -> sending.share(action.style)
            is ForgeAction.Download -> sending.download(action.document)
            ForgeAction.Retry -> viewModelScope.launch(press.worker) { painter.retry() }
            ForgeAction.Left -> state.update { it.copy(exit = null) }
            else -> Unit
        }
    }

    private suspend fun open(restored: CardDraft?) {
        val remote = route.card?.let { bookRefJson.decodeFromString<CardPrint>(it) }
        val draft = restored?.forPassage(passage.original)
            ?: cardStore.open(route.quoteId, passage, remote)
        val kept = route.quoteId?.let { cardStore.card(it).first() }.live(remote)
        val first = if (kept == null) draft.dressed(CardLimits(passage.cover != null)) else draft

        val styles = shelf.first()

        state.update { it.opened(first, kept?.draft?.forPassage(passage.original), styles) }

        if (kept != null && !state.value.fresh) viewModelScope.launch(press.worker) { painter.show(kept) }
    }

    private fun edit(edit: CardEdit) {
        commit { work ->
            val draft = with(state.value) { work.draft.edited(edit) }

            work.edited(draft, edit.thread, SystemClock.elapsedRealtime())
        }

        val current = state.value

        if (edit is WordEdit.Mark && !current.shelf.marked && current.recipe?.words?.let(edit::drawnOn) == true) {
            viewModelScope.launch { cardStore.marked() }
        }
    }

    private fun commit(change: (CardWork) -> CardWork) {
        val work = state.value.work ?: return
        val next = change(work)

        state.update { it.copy(work = next, preview = null, justKept = null) }

        if (next.draft == work.draft) return

        saved.write(DRAFT, next.draft)
        drafts.changed(next.draft)
    }

    private fun show(view: ForgeView) {
        val picker = state.value.view.picker?.takeIf { it.touched && view.picker == null }
        val picked = state.value.recipe?.let { recipe -> picker?.target?.of(recipe.look) }

        state.update { it.copy(view = view) }
        saved.write(VIEW, view)

        if (picked != null) viewModelScope.launch { cardStore.picked(picked) }
    }

    private fun import(uri: Uri) {
        viewModelScope.launch {
            val photo = cardPrints.importPhoto(uri)

            if (photo == null) host.say(UiText.Resource(R.string.forge_photo_failed_message))
            else edit(SceneEdit.Picture(CardPicture(PictureSource.PHOTO), photo))
        }
    }

    private fun save() {
        val current = state.value
        val draft = current.work?.draft

        if (draft == null || current.task != null || !current.fresh) return

        state.update { it.copy(task = ForgeTask.SAVE) }
        viewModelScope.launch {
            val result = withContext(NonCancellable) {
                drafts.replacing({ cardStore.save(route.quoteId, passage, draft.sent()) }) { it is ApiResult.Success }
            }

            state.update { it.copy(task = null, exit = if (result is ApiResult.Success) ForgeExit() else it.exit) }

            if (result is ApiResult.Error) host.say(UiText.Resource(R.string.forge_save_failed_message))
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ForgeViewModel(createSavedStateHandle(), container.cardStore, container.cardPrints,
                    container.cardStyles)
            }
        }
    }
}

/** The style a new card starts with was made for another novel. */
private fun CardDraft.dressed(limits: CardLimits): CardDraft =
    copy(recipe = recipe.copy(look = limits.dress(recipe.look)))

private inline fun <reified T> SavedStateHandle.read(key: String): T? =
    get<String>(key)?.let { bookRefJson.decodeFromString<T>(it) }

private inline fun <reified T> SavedStateHandle.write(key: String, value: T) {
    this[key] = bookRefJson.encodeToString(value)
}
