package com.novelrealm.mobile.app.catalogeditor

import androidx.compose.ui.graphics.Color
import com.novelrealm.mobile.core.designsystem.palette.NrColorChoice

internal object EditorSample {
    val Ground = Color(0xFF210B08)
    private val Ember = Color(0xFFC43E1F)
    private val Mist = Color(0xFFE6F2ED)

    val colors = listOf(NrColorChoice(0, "Automatique", Ember, Mist), NrColorChoice(1, "Rouge", Ember),
        NrColorChoice(2, "Vert d’eau", Color(0xFFA0CFBB)), NrColorChoice(3, "Brun", Color(0xFF4F1D15)),
        NrColorChoice(4, "Nuit", Ground), NrColorChoice(5, "Brume", Mist), NrColorChoice(6, "Or", Color(0xFFD9B36A)))
}
