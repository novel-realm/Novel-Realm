package com.novelrealm.baselineprofile.member

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.novelrealm.baselineprofile.journey.EDIT_PROFILE
import com.novelrealm.baselineprofile.journey.LIBRARY_TAB
import com.novelrealm.baselineprofile.journey.PROFILE_QUOTES_TAB
import com.novelrealm.baselineprofile.journey.await
import com.novelrealm.baselineprofile.journey.backTo
import com.novelrealm.baselineprofile.journey.clickUntil
import com.novelrealm.baselineprofile.journey.dragProfileUntil
import com.novelrealm.baselineprofile.journey.findInRow
import com.novelrealm.baselineprofile.journey.openProfile
import com.novelrealm.baselineprofile.journey.poll
import java.util.regex.Pattern

private val EDIT_FORM: BySelector = By.text("Identité")
private val BELL: BySelector = By.desc(Pattern.compile("Notifications(, .*)?"))
private val UNREAD_FILTER: BySelector = By.desc("Non lues")
private val ALL_FILTER: BySelector = By.desc("Toutes")

/** A notification, by the line naming its novel and chapter, or the inbox empty of them. */
private val NOTIFICATION: BySelector = By.text(Pattern.compile(".+ · .+|Aucune notification.*", Pattern.DOTALL))

/**
 * The tabs of the profile, as its pager shows them. The library one shows only when the member shares a shelf, and
 * the QA account shares none.
 */
private val PROFILE_TABS = listOf("Citations", "Commentaires", "Activité", "Stats")

private val SCROLLING_TAB_ROW: BySelector =
    By.scrollable(true).hasDescendant(By.text(Pattern.compile(PROFILE_TABS.joinToString("|"))))

/**
 * The button of the own profile's header, at its top: the tabs under the header may sit below the screen, with
 * favourite novels or a large font.
 */
internal val PROFILE_HEADER: BySelector = EDIT_PROFILE

fun UiDevice.awaitOwnProfile() {
    openProfile()
    await(PROFILE_HEADER, "the header of the profile")
}

/**
 * Drags the profile up until its tab row sits in the upper half of the screen: under the header of a member with
 * favourite novels, or in a large font, it sits at the bottom, under the bottom bar, or below the screen.
 */
fun UiDevice.revealProfileTabs() {
    dragProfileUntil("the tabs of the profile in the upper half of the screen") {
        findObject(PROFILE_QUOTES_TAB)?.takeIf { it.visibleBounds.bottom < displayHeight / 2 }
    }
}

fun UiDevice.browseProfileTabs() {
    (PROFILE_TABS.drop(1) + PROFILE_TABS.first()).forEach { label ->
        poll("the tab $label of the profile") {
            profileTab(label, selected = true) ?: profileTab(label, selected = false)?.let {
                it.click()
                null
            }
        }

        waitForIdle()
    }
}

/**
 * The tab of the pager that [label] names: the selected one holds its label and is no longer clickable, and the row
 * keeps it in view. Another is scrolled into view when the row scrolls.
 */
private fun UiDevice.profileTab(label: String, selected: Boolean): UiObject2? {
    val shown = By.text(label)

    return if (selected) findObject(By.selected(true).hasDescendant(shown))
    else findInRow(SCROLLING_TAB_ROW, By.clickable(true).hasDescendant(shown))
}

fun UiDevice.openEditProfile() {
    enter(EDIT_PROFILE, EDIT_FORM, "the form of the profile")
}

fun UiDevice.closeEditProfile() {
    backTo(PROFILE_HEADER, "the profile, the form closed")
}

fun UiDevice.openNotifications() {
    clickUntil(UNREAD_FILTER, "the notifications") { findObject(BELL) }
    await(NOTIFICATION, "the notifications or their empty state")
}

fun UiDevice.closeNotifications() {
    backTo(LIBRARY_TAB, "the library, the notifications closed")
}

fun UiDevice.filterNotifications() {
    listOf(UNREAD_FILTER, ALL_FILTER).forEach { filter ->
        await(filter, "the filter of the notifications").click()
        waitForIdle()
        await(NOTIFICATION, "the filtered notifications")
    }
}
