package com.novelrealm.mobile.feature.quote.forge

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.carddesign.CardDesignRepository
import com.novelrealm.mobile.core.data.cardprint.artwork.CardArtwork
import com.novelrealm.mobile.core.data.cardprint.drafting.CardEdit
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneSet
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneText
import com.novelrealm.mobile.core.data.cardprint.drafting.apply
import com.novelrealm.mobile.core.data.cardprint.drafting.settledRewrite
import com.novelrealm.mobile.core.data.cardprint.export.CardExporter
import com.novelrealm.mobile.core.data.cardprint.export.INSTAGRAM
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.quotecard.CardArchive
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.PictureSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.data.quotecard.QuoteCardStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.quote.drafting.CardAutosave
import com.novelrealm.mobile.feature.quote.drafting.CardHistory
import com.novelrealm.mobile.feature.quote.drafting.CardKeys
import com.novelrealm.mobile.feature.quote.drafting.CardSeed
import com.novelrealm.mobile.feature.quote.drafting.SeedGiven
import com.novelrealm.mobile.feature.quote.sharing.ForgeHost
import com.novelrealm.mobile.feature.quote.sharing.ForgeSharing
import com.novelrealm.mobile.feature.quote.sharing.REJECTED
import com.novelrealm.mobile.feature.quote.thumbnail.LaneThumbnails
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private const val CARD = "card"
private const val QUOTE_ID = "quoteId"
private const val REWRITE = "rewrite"

/**
 * La Forge: one card, edited live. Every change is applied, kept on this device as a draft a moment later and
 * undoable; nothing asks before it happens, and "Enregistrer" saves the card the profile shows. The scenes are built
 * on the worker, the latest change winning.
 */
internal class ForgeViewModel(
    private val saved: SavedStateHandle,
    private val mediaRepository: CardMediaRepository,
    private val quoteRepository: QuoteRepository,
    private val sessionStore: SessionStore,
    private val cardDesigns: CardDesignRepository,
) : ViewModel() {
    private val route = saved.toRoute<ForgeRoute>()
    private val store = mediaRepository.cards(sessionStore.userId()?.let { "id/$it" }
        ?: "reader/${sessionStore.pseudo.value.orEmpty()}")
    private val state = MutableStateFlow(ForgeUiState(bookRefJson.decodeFromString<CardPassage>(route.passage),
        QuoteLink.of(route)))
    val uiState: StateFlow<ForgeUiState> = state.asStateFlow()
    private val history = CardHistory()
    private val artwork = CardArtwork(mediaRepository, store.photos)
    private val undos = mutableMapOf<String, () -> Unit>()
    private val host = ForgeHost({ state.value }, { change -> state.update(change) }, { notice, undo ->
        undo?.let { undos[notice.id] = it }
        state.update { it.copy(notices = it.notices + notice) }
    }) { text }

    private lateinit var scenes: SceneSet
    private lateinit var autosave: CardAutosave
    private lateinit var sharing: ForgeSharing
    private lateinit var thumbnails: LaneThumbnails
    private var building: Job? = null
    private var keeping: Job? = null
    private var gestureStart: QuoteCard? = null
    private var notices = 0

    init {
        viewModelScope.launch { open() }
    }

    fun onAction(action: ForgeAction) {
        when (action) {
            is ForgeAction.Edit -> edit(action.edit, action.final)
            is ForgeAction.History -> history.travel(state.value.card ?: return, action.back)?.let(::commit)
            is ForgeAction.Looks -> looks(action.command)
            is ForgeAction.Photo -> importPhoto(action.uri)
            is ForgeAction.Send, is ForgeAction.Document -> sharing.onAction(action)
            is ForgeAction.Retry -> if (action.target == RetryTarget.QUOTE) saveQuote() else loadPictures()
            is ForgeAction.Notice -> {
                undos.remove(action.id).takeIf { action.result == NrNoticeResult.Performed }?.invoke()
                state.update { it.dismissed(action.id) }
            }
            is ForgeAction.Rewrite -> rewrite(action.open)
            ForgeAction.Save, ForgeAction.Publish -> save(compose = action == ForgeAction.Publish)
            ForgeAction.Leave -> viewModelScope.launch { withContext(NonCancellable) { autosave.flush() } }
            else -> {
                state.update { it.reduce(action) }
                rebuild()
            }
        }
    }

    private suspend fun open() {
        scenes = mediaRepository.prepare { SceneSet(mediaRepository.resources) }
        sharing = ForgeSharing(viewModelScope, CardExporter(mediaRepository, scenes), host)

        val archive = try {
            mediaRepository.prepare { store.open() }
        } catch (_: IOException) {
            CardArchive()
        }

        val passage = state.value.passage
        val keys = CardKeys.of(passage, quoteId)
        val given = SeedGiven(saved.get<String>(CARD)?.let { Json.decodeFromString<QuoteCard>(it) },
            route.design?.let { Json.decodeFromString<QuoteCard>(it) })
        val (card, kept) = mediaRepository.prepare {
            CardSeed.open(archive, keys, given) { card, ratio -> scenes.fits(card, passage, ratio) }
        }

        autosave = CardAutosave(viewModelScope, mediaRepository, store, keys.current, cardDesigns)
        thumbnails = LaneThumbnails(scenes)
        state.update { it.copy(card = card, kept = kept, looks = archive.looks, hint = !archive.hinted) }
        rebuild()

        if (!archive.hinted) runCatching { mediaRepository.prepare { store.hinted() } }

        if (route.anchor != null && quoteId == null) saveQuote()

        loadPictures()
        viewModelScope.launch { state.update { it.copy(instagram = mediaRepository.appIcon(INSTAGRAM)) } }
    }

    private fun edit(edit: CardEdit, final: Boolean) {
        val card = state.value.card ?: return
        val next = card.apply(edit, state.value.passage.original)

        if (!final) {
            if (gestureStart == null) gestureStart = card
            state.update { it.copy(card = next) }

            return rebuild()
        }

        val start = gestureStart ?: card
        gestureStart = null

        if (next != start) history.push(start, REWRITE.takeIf { edit is CardEdit.Rewrite })

        commit(next, record = next != start)
    }

    private fun commit(card: QuoteCard, record: Boolean = true) {
        val authorWanted = card.signature.author && state.value.passage.author == null
        saved[CARD] = Json.encodeToString(QuoteCard.serializer(), card)
        state.update { it.copy(card = card, canUndo = history.canUndo, canRedo = history.canRedo) }

        if (record) autosave.changed(card)

        if (authorWanted) loadPictures()

        rebuild()
    }

    private fun rewrite(open: Boolean) {
        history.seal()
        state.update { it.copy(rewriting = open, trimming = false) }

        val card = state.value.card ?: return

        if (!open) commit(card.settledRewrite(state.value.passage.original))
    }

    /**
     * Saves the card as it stands, the one the profile shows, awaiting the server before the composer; “Save”
     * then closes the forge, at once when the card is saved already. The quote being kept is awaited first, so that the
     * card is saved under it, which the server then receives, even once the forge has closed.
     */
    private fun save(compose: Boolean) {
        val current = state.value
        val card = current.card?.takeUnless { current.saving } ?: return

        if (card == current.kept && !compose) return state.update { it.copy(closing = true) }

        state.update { it.copy(saving = true) }
        viewModelScope.launch {
            keeping?.join()

            val done = autosave.save(card, awaitServer = compose)
            state.update { it.saved(card, done, compose) }

            if (!done) host.post(NrNotice("${REJECTED}save-${++notices}",
                UiText.Resource(R.string.quote_card_save_failed_message)), null)
        }
    }

    private fun rebuild() {
        val current = state.value
        val card = current.card ?: return
        val request = current.stageRequest(card)
        val text = text

        building?.cancel()
        building = viewModelScope.launch {
            val staged = mediaRepository.prepare { scenes.stage(request, text) }
            state.update { it.staged(staged) }

            if (current.tool != ForgeTool.MODELE) return@launch

            val strip = mediaRepository.prepare { thumbnails.strip(card, text, current.looks) }
            state.update { it.copy(strip = strip) }
        }
    }

    private fun looks(command: LookCommand) {
        val card = state.value.card ?: return

        viewModelScope.launch {
            val archive = mediaRepository.changed(store, command, card.look) ?: return@launch

            state.update { it.copy(looks = archive.looks) }
            rebuild()

            lookNotice(command, ++notices, ::onAction)?.let { host.post(it.first, it.second) }
        }
    }

    private fun importPhoto(uri: Uri?) {
        uri ?: return

        viewModelScope.launch {
            val photo = artwork.importPhoto(uri)

            if (photo == null) return@launch host.post(NrNotice("photo-${++notices}",
                UiText.Resource(R.string.quote_photo_open_failed_message)), null)

            mediaRepository.prepare { scenes.show(artwork.cover, photo.bitmap) }
            state.update { it.copy(swatches = it.swatches.copy(photo = photo.bitmap)) }
            edit(CardEdit.Picture(PictureSource.PHOTO, photo.id), final = true)
        }
    }

    private fun loadPictures() {
        val passage = state.value.passage
        val card = state.value.card ?: return

        viewModelScope.launch {
            val incomplete = passage.novel.isBlank() || (card.signature.author && passage.author == null)
            val book = passage.novelRef?.takeIf { incomplete }

            book?.let { found -> state.update { it.withBook(found.title, null, found.cover) } }

            val url = resolveImageUrl(state.value.passage.cover)
            artwork.cover = url?.let { mediaRepository.image(it) }

            val photo = artwork.photo(card.picture)?.bitmap
            mediaRepository.prepare { scenes.show(artwork.cover, photo) }
            state.update { it.pictured(url != null, scenes.pictures) }
            rebuild()
        }
    }

    private fun saveQuote() {
        val chapterId = route.chapterId ?: return
        val anchor = route.anchor?.let { Json.decodeFromString<CreateQuoteRequest>(it) } ?: return

        state.update { it.copy(quote = QuoteLink.Saving) }
        keeping = viewModelScope.launch {
            when (val result = quoteRepository.create(chapterId, anchor)) {
                is ApiResult.Success -> {
                    saved[QUOTE_ID] = result.data.id
                    state.update { it.copy(quote = QuoteLink.Saved(result.data.id, result.data.publishedPostId)) }
                    autosave.rekey(QuoteCardStore.quoteKey(result.data.id))
                }
                is ApiResult.Error -> state.update { it.copy(quote = QuoteLink.Failed) }
            }
        }
    }

    private val quoteId: Long? get() = saved.get<Long>(QUOTE_ID) ?: route.quoteId

    private val text: SceneText get() = SceneText(state.value.passage, sessionStore.pseudo.value)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ForgeViewModel(createSavedStateHandle(), container.cardMediaRepository, container.quoteRepository,
                    container.sessionStore, container.cardDesignRepository)
            }
        }
    }
}
