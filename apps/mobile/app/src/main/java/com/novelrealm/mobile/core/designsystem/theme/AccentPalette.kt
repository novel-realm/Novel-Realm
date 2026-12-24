package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents

/**
 * One of the six colours a member can give their profile, which also tell avatars and covers without a picture apart.
 * [light] ends the gradient that [base] starts, and [inkLight] is the shade a white letter reads on.
 */
@Immutable
data class AccentPalette(val base: Color, val light: Color, val inkLight: Color) {
    companion object {
        /**
         * The colours by the name the server keeps, in the order the profile offers them. Lazy: [Accents] makes its
         * colours with this class, so a map built as the class loads holds only nulls when a cover or an avatar reads
         * [Accents] first.
         */
        val named: Map<String, AccentPalette> by lazy {
            mapOf(
                "crimson" to Accents.crimson,
                "ember" to Accents.ember,
                "amber" to Accents.amber,
                "emerald" to Accents.emerald,
                "azure" to Accents.azure,
                "violet" to Accents.violet,
            )
        }

        /** The colour of [name], null for a name that is none of the six. */
        fun find(name: String?): AccentPalette? = named[name]
    }
}
