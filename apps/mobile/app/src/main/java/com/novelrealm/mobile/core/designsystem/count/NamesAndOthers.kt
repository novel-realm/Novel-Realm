package com.novelrealm.mobile.core.designsystem.count

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

private const val PAIR = 2

/**
 * « Nox », « Nox et Kaito », « Nox et 3 autres » or « Nox, Kaito et 3 autres »: the first one or two [names], then how
 * many others there are out of [total]. A sentence takes the whole as its subject.
 */
fun namesAndOthers(names: List<UiText>, total: Int): UiText {
    val first = names.firstOrNull() ?: return UiText.Raw("")
    val second = names.getOrNull(1)
    val others = total - names.size.coerceAtMost(PAIR)

    return when {
        second == null && others <= 0 -> first
        second == null -> UiText.Plural(R.plurals.common_name_and_others, others, listOf(first, others))
        others <= 0 -> UiText.Resource(R.string.common_names_pair, listOf(first, second))
        else -> UiText.Plural(R.plurals.common_names_pair_and_others, others, listOf(first, second, others))
    }
}

/** Whom a sentence names out of [total] people: both of two, else the first alone, who stands for all of them. */
fun <T> List<T>.pairOrFirst(total: Int): List<T> = take(if (total == PAIR) PAIR else 1)
