package com.novelrealm.mobile.core.designsystem.text

import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources

private const val MAX_ARGUMENTS = 4

/**
 * A text a ViewModel, a state or a formatter hands to the screen without resolving it: it is resolved at composition,
 * so a language change shows the new language even in a state that survived the activity's recreation. Never persist
 * one: resource ids change between builds. An argument may itself be a [UiText].
 */
@Immutable
sealed interface UiText {
    data class Resource(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any> = listOf(count)) : UiText

    /** What a member or the server wrote, shown as served: never product copy. */
    data class Raw(val text: String) : UiText
}

@Composable
@ReadOnlyComposable
fun UiText.resolve(): String = resolve(LocalResources.current)

/** Resolves outside composition, for a notification or a worker: pass a context localised to the app language. */
fun UiText.resolve(context: Context): String = resolve(context.resources)

internal fun UiText.resolve(resources: Resources): String = when (this) {
    is UiText.Resource -> resources.text(id, args.map { if (it is UiText) it.resolve(resources) else it })
    is UiText.Plural -> resources.quantityText(id, count, args.map { if (it is UiText) it.resolve(resources) else it })
    is UiText.Raw -> text
}

// String.format ignores the arguments a text does not use, so the list is padded to a fixed count rather than spread.
private fun Resources.text(@StringRes id: Int, args: List<Any>): String {
    if (args.isEmpty()) return getString(id)

    val (first, second, third, fourth) = args.padded()

    return getString(id, first, second, third, fourth)
}

private fun Resources.quantityText(@PluralsRes id: Int, count: Int, args: List<Any>): String {
    if (args.isEmpty()) return getQuantityString(id, count)

    val (first, second, third, fourth) = args.padded()

    return getQuantityString(id, count, first, second, third, fourth)
}

private fun List<Any>.padded(): List<Any> {
    require(size <= MAX_ARGUMENTS) { "A text takes at most $MAX_ARGUMENTS arguments" }

    return this + List(MAX_ARGUMENTS - size) { "" }
}
