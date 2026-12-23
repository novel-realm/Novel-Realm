package com.novelrealm.mobile.core.data.submission

import com.novelrealm.mobile.core.data.composer.DraftFolder
import kotlinx.serialization.builtins.serializer

/** Which slot [screen] last wrote in each field several slots of [place] share, found again once the app was closed. */
internal class LastWrittenSlots(private val drafts: DraftFolder?, private val place: String,
    private val screen: Any) {
    /** Names the [slot] written in [field]; null for the slot of the field itself. */
    fun set(field: String, slot: String?) {
        if (slot == null) drafts?.clear(name(field), screen)
        else drafts?.save(name(field), String.serializer(), slot, screen)
    }

    suspend fun of(field: String): String? = drafts?.load(name(field), String.serializer())

    private fun name(field: String) = "$place-$field-last"
}
