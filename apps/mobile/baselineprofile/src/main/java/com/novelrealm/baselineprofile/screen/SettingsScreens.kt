package com.novelrealm.baselineprofile.screen

import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.novelrealm.baselineprofile.journey.await
import com.novelrealm.baselineprofile.journey.backTo
import com.novelrealm.baselineprofile.journey.clickUntil
import com.novelrealm.baselineprofile.journey.mainScrollable
import com.novelrealm.baselineprofile.journey.openProfile

// The settings rows are found by their summaries: their titles repeat on the screens they open, and in the tabs.
private val SETTINGS_BUTTON = By.desc("Paramètres")
private val SETTINGS = By.text("Thème, langue, format de date")
private const val READER_ROW = "Fond, police, mise en page, discussions"
private val READER_SETTINGS = By.text("Fond de lecture")
private val CANCEL = By.text("Annuler")

private const val SETTINGS_FLINGS = 2

/** Opens the settings from the profile, as the gear opens More. */
fun UiDevice.openSettings() {
    openProfile()

    val more = By.text("Paramètres")

    clickUntil(more, "More") { findObject(SETTINGS_BUTTON) }
    clickUntil(SETTINGS, "the settings") { findObject(more) }
}

/** Opens the reader settings, scrolls them, opens the choice of the background and cancels it, then goes back. */
fun UiDevice.browseReaderSettings() {
    clickUntil(READER_SETTINGS, "the reader settings") { findObject(By.text(READER_ROW)) }
    flingBoth(SETTINGS_FLINGS) { mainScrollable("the reader settings") }
    clickUntil(CANCEL, "the choice of the background") { findObject(READER_SETTINGS) }
    findObject(CANCEL).click()
    await(READER_SETTINGS, "the reader settings after the choice")
    backTo(SETTINGS, "the settings")
}
