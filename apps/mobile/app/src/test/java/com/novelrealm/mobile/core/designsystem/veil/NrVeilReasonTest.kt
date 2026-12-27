package com.novelrealm.mobile.core.designsystem.veil

import com.novelrealm.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NrVeilReasonTest {
    @Test
    fun whatTheServerWithheldIsBeyondTheReadingEvenWhenItIsMarked() {
        assertEquals(NrVeilReason.Beyond, NrVeilUiState(spoilerHidden = true, spoiler = true).reason)
        assertEquals(R.string.kit_spoiler_beyond_label, NrVeilUiState(spoilerHidden = true).reason?.label)
    }

    @Test
    fun anOpenItemItsAuthorMarkedKeepsTheVeilOfASpoiler() {
        assertEquals(NrVeilReason.Marked, NrVeilUiState(spoiler = true).reason)
        assertEquals(R.string.common_spoiler_label, NrVeilReason.Marked.label)
    }

    @Test
    fun theViewersOwnItemsTheOnesTheyRevealedAndTheUnmarkedOnesShow() {
        assertNull(NrVeilUiState(spoiler = true, mine = true).reason)
        assertNull(NrVeilUiState(spoiler = true, revealed = true).reason)
        assertNull(NrVeilUiState().reason)
    }

    @Test
    fun aRevealKeepsTheVeilOfWhatTheServerStillWithholds() {
        val both = NrVeilUiState(spoilerHidden = true, spoiler = true, revealed = true)

        assertEquals(NrVeilReason.Beyond, both.reason)
        assertNull(both.copy(spoilerHidden = false).reason)
        assertNull(both.copy(mine = true, revealed = false).reason)
    }
}
