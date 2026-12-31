package com.novelrealm.mobile.feature.forge.keep

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.feature.forge.editor.ForgeShelf
import com.novelrealm.mobile.feature.forge.editor.StyleCommand
import com.novelrealm.mobile.feature.forge.tile.label
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The saved look can survive the deletion of its name. Only announce a name we still know. */
internal fun ForgeShelf.startNotice(id: String): UiText? {
    if (id == CardStyle.GREAT_SKY.id) return UiText.Resource(R.string.forge_style_first_off_message)

    val name = styles.find { it.id == id }?.let { UiText.Raw(it.name) }
        ?: CardStyle.of(id)?.let { UiText.Resource(it.label) }
        ?: return null

    return UiText.Resource(R.string.forge_style_first_on_message, listOf(name))
}

/** The styles the member keeps: what they do to one, and what it says back. */
internal class StyleKeeper(private val host: ForgeHost, private val styles: CardStyles, private val cards: CardStore) {
    private var keeping = false

    fun run(command: StyleCommand) {
        host.scope.launch {
            when (command) {
                StyleCommand.Keep -> keep()
                is StyleCommand.Rename -> settled(styles.rename(command.id, command.name))
                is StyleCommand.First -> first(command.style)
                is StyleCommand.Delete -> delete(command.style)
            }
        }
    }

    /** The card stays as it was: its new style wears the ring for being just like it. */
    private suspend fun keep() {
        val recipe = host.state.value.work?.draft?.recipe ?: return

        if (keeping) return

        keeping = true

        val result = styles.keep(recipe)
        keeping = false

        when (result) {
            is ApiResult.Error -> host.say(result.toUiText())
            is ApiResult.Success -> host.change {
                if (it.work?.draft?.recipe == recipe) it.copy(justKept = result.data.id) else it
            }
        }
    }

    private suspend fun first(style: SavedStyle) {
        if (!settled(styles.chooseFirst(style.id.takeUnless { style.first }))) return

        val next = cards.preferences.first().start.look

        host.state.value.shelf.startNotice(next.style)?.let { host.say(it) }
    }

    private suspend fun delete(style: SavedStyle) {
        val before = host.state.value.shelf.styles

        if (settled(styles.delete(style.id))) {
            host.say(UiText.Resource(R.string.forge_style_deleted_message)) { settled(styles.undo(style, before)) }
        }
    }

    private fun settled(result: ApiResult<Unit>): Boolean {
        if (result is ApiResult.Error) host.say(result.toUiText())

        return result is ApiResult.Success
    }
}
