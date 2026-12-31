package com.novelrealm.mobile.feature.reader.overlay

import androidx.compose.ui.input.key.Key
import com.novelrealm.mobile.feature.reader.page.screenState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderVolumeKeysTest {
    private val keys = VolumePress()

    @Test
    fun aTapMovesOnlyOnReleaseAndNeverAfterCancellationOrWithoutItsPress() {
        assertFalse(keys.accept(Key.VolumeDown, up = false, repeats = 0, canceled = false))
        assertTrue(keys.accept(Key.VolumeDown, up = true, repeats = 0, canceled = false))
        assertFalse(keys.accept(Key.VolumeDown, up = true, repeats = 0, canceled = false))

        assertFalse(keys.accept(Key.VolumeUp, up = false, repeats = 0, canceled = false))
        assertFalse(keys.accept(Key.VolumeUp, up = true, repeats = 0, canceled = true))
    }

    @Test
    fun holdingScrollsOnEachRepeatAndStopsOnRelease() {
        assertFalse(keys.accept(Key.VolumeUp, up = false, repeats = 0, canceled = false))
        assertTrue(keys.accept(Key.VolumeUp, up = false, repeats = 1, canceled = false))
        assertTrue(keys.accept(Key.VolumeUp, up = false, repeats = 2, canceled = false))
        assertFalse(keys.accept(Key.VolumeUp, up = true, repeats = 0, canceled = false))
    }

    @Test
    fun theBarsAndPanelsGiveTheKeysBackToTheSystem() {
        val screen = screenState(listOf("A paragraph."))

        assertTrue(screen.readingText)
        screen.chrome.showBars()
        assertFalse(screen.readingText)
        screen.chrome.hideBars()

        screen.chrome.toggleSettings()
        assertFalse(screen.readingText)
        screen.chrome.closeSettings()

        screen.chrome.cover()
        assertFalse(screen.readingText)
        screen.chrome.uncover()
        assertTrue(screen.readingText)
    }
}
