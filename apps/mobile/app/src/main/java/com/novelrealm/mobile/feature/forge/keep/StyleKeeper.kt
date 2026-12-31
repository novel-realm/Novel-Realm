package com.novelrealm.mobile.feature.forge.keep

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.feature.forge.editor.StyleCommand
import kotlinx.coroutines.launch

/** The styles the member keeps: what they do to one, and what it says back. */
internal class StyleKeeper(private val host: ForgeHost, private val styles: CardStyles) {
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

        if (result is ApiResult.Error) host.say(result.toUiText())
    }

    private suspend fun first(style: SavedStyle) {
        if (!settled(styles.chooseFirst(style.id.takeUnless { style.first }))) return

        host.say(
            if (style.first) UiText.Resource(R.string.forge_style_first_off_message)
            else UiText.Resource(R.string.forge_style_first_on_message, listOf(style.name)),
        )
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
