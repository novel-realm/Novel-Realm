package com.novelrealm.mobile.app.catalogexamples

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

internal val TypeFamily = CatalogFamily("Typographie") {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
        NrTextRole.entries.forEach { role -> NrText(role, samples.getValue(role)) }
    }
}

private val samples = mapOf(
    NrTextRole.Display to "Les Marées d’Ardent",
    NrTextRole.Headline to "Bibliothèque",
    NrTextRole.Title to "Votre collection",
    NrTextRole.Section to "Cette semaine",
    NrTextRole.Item to "Le Sommet rouge",
    NrTextRole.Body to "La mer s’était retirée pendant la nuit.",
    NrTextRole.Secondary to "Le prochain chapitre est disponible.",
    NrTextRole.Detail to "Téléchargé sur cet appareil",
    NrTextRole.Label to "Reprendre la lecture",
    NrTextRole.Meta to "Chapitre 12 sur 40",
    NrTextRole.Subhead to "Les lectures de la semaine",
    NrTextRole.Caption to "Illustration de couverture",
    NrTextRole.Header to "Publications",
    NrTextRole.Post to "Cette fin change tout. Quelle sera la suite ?",
    NrTextRole.PostName to "Camille",
    NrTextRole.PostWords to "Enfin écrit mon avis.",
    NrTextRole.PostMeta to "2 h",
    NrTextRole.Inherit to "Texte hérité du composant parent",
)
