package com.novelrealm.baselineprofile.journey

import androidx.test.uiautomator.UiDevice

/** Waits for the tab of the library in the bottom bar, which every tab shows once the app has its session. */
fun UiDevice.awaitLibrary() {
    poll("the library") { tab(LIBRARY_TAB) }
}

/**
 * Opens the Profil tab and waits for its header, which shows whatever the member has: no photo, or favourite novels
 * that push the tabs of the page below the screen.
 */
fun UiDevice.openProfile() {
    clickUntil(EDIT_PROFILE, "the profile") { tab(PROFILE_TAB) }
}
