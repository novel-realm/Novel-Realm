package com.novelrealm.mobile.core.designsystem.dialog

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NrConfirmDialogTest {
    @Test
    fun theExactConfirmationTextIsRequiredAndAnOutstandingRequestCannotBeRepeated() {
        val prompt = NrConfirmation("Effacer", "Brouillons", "Supprimer", requiredText = "Alix")
        assertFalse(prompt.canConfirm)
        assertFalse(prompt.copy(input = TextFieldValue("alix")).canConfirm)
        assertTrue(prompt.copy(input = TextFieldValue("Alix")).canConfirm)
        assertFalse(prompt.copy(input = TextFieldValue("Alix"), busy = true).canConfirm)
    }

    @Test
    fun aConfirmationThatCannotRunNowKeepsItsButtonOff() {
        val prompt = NrConfirmation("Tout retirer", "Historique", "Valider", destructive = true)

        assertTrue(prompt.canConfirm)
        assertFalse(prompt.copy(enabled = false).canConfirm)
    }

    @Test
    fun aConfirmationAcceptsOnlyAnEnabledFieldWithoutErrors() {
        val field = NrFieldModel(TextFieldValue("Summer"), "Name", help = "Required")
        val prompt = NrConfirmation("Rename", "", "Save", field = field)

        assertTrue(prompt.canConfirm)
        assertFalse(prompt.copy(field = field.copy(error = "Taken")).canConfirm)
        assertFalse(prompt.copy(field = field.copy(enabled = false)).canConfirm)
        assertFalse(prompt.copy(busy = true).canConfirm)
    }

    @Test
    fun aConfirmationThatFailedMayBeTriedAgainWithTheSameField() {
        val field = NrFieldModel(TextFieldValue("https://example.org"), "Link", NrFieldKind.Link)

        assertTrue(NrConfirmation("Add", "", "Add", field = field, error = "No answer", attempt = 1).canConfirm)
    }

    @Test
    fun aNumericFieldRequestsTheNumberKeyboardAndStillRequiresAValidCount() {
        val field = NrFieldModel(TextFieldValue("0"), "Count", NrFieldKind.Number)
        val prompt = NrConfirmation("Download", "", "Download", field = field, enabled = false)

        assertEquals(KeyboardType.Number, field.keyboardOptions.keyboardType)
        assertFalse(prompt.canConfirm)
    }
}
