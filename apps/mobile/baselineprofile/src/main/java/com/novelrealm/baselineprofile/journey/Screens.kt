package com.novelrealm.baselineprofile.journey

import android.os.SystemClock
import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

// What the journeys recognise on screen. The app sets no test tags, so these are its visible French labels and the
// descriptions of its icons: a label that changes in the app changes here.
internal val SIGN_IN_BUTTON: BySelector = By.text("Se connecter")
// The tab of the library in the bottom bar, which every tab shows: the start of the app waits for it.
internal val LIBRARY_TAB: BySelector = By.text("Bibliothèque")
internal val EXPLORE_TAB: BySelector = By.text("Explorer")
internal val PROFILE_TAB: BySelector = By.text("Profil")
internal val SEARCH_BUTTON: BySelector = By.desc("Rechercher")
internal val TEXT_FIELD: BySelector = By.clazz("android.widget.EditText")
// The library has a search button and a search field too: Explorer shows itself by its tabs, a browse by its listings.
internal val SOURCES_TAB: BySelector = By.text("Sources")
internal val EXTENSIONS_TAB: BySelector = By.text("Extensions")
internal val EXPLORE_TABS: BySelector = By.hasDescendant(SOURCES_TAB).hasDescendant(EXTENSIONS_TAB)
internal val SOURCE_ROW: BySelector = By.text(BENCHMARK_SOURCE)
internal val EXTENSION_ADD: BySelector = By.desc("Ajouter")
internal val BROWSE_LISTING: BySelector = By.text("Populaire")
// The photo of the header of a profile, « Photo de profil : pseudo », and the one it opens, « Photo de profil de … ».
internal val PROFILE_AVATAR: BySelector = By.desc(Pattern.compile("Photo de profil.*"))
internal val EDIT_PROFILE: BySelector = By.desc("Modifier le profil")
internal val PROFILE_QUOTES_TAB: BySelector = By.text("Citations")
internal val NOTIFICATION_ALLOW: BySelector = By.res("com.android.permissioncontroller", "permission_allow_button")

/** How long a screen may take to show its content, a network request included. */
internal const val CONTENT_TIMEOUT_MS = 15_000L

private const val POLL_INTERVAL_MS = 100L
private const val DRAG_STEPS = 20
private const val DRAG_SHARE = 4
private const val ARRIVAL_TIMEOUT_MS = 2_000L
private const val BACK_PRESSES = 3
private const val BACK_ARRIVAL_MS = 3_000L
private const val LOG_TAG = "NovelRealmBenchmark"

/** What a failure reports of the screen: enough labels to tell which screen it was, each cut short. */
private const val LABELS_REPORTED = 30
private const val LABEL_LENGTH = 40
private val LABELED: Pattern = Pattern.compile("(?s).+")

internal fun UiDevice.await(selector: BySelector, what: String): UiObject2 =
    wait(Until.findObject(selector), CONTENT_TIMEOUT_MS) ?: error("Timed out waiting for $what, ${screenShown()}")

/** The tallest scrollable that covers most of the screen: the grid of a browse, the list of a settings screen. */
internal fun UiDevice.mainScrollable(what: String): UiObject2 = poll(what) {
    findObjects(By.scrollable(true))
        .filter { it.visibleBounds.height() > displayHeight / 2 }
        .maxByOrNull { it.visibleBounds.height() }
}

/**
 * Clicks what [target] finds until [arrival] shows. A list that reloads may replace its item under the click, and the
 * first touch on a screen that has just appeared is sometimes lost; [target] returns null where a click must not land,
 * such as on a screen other than the one it clicks on, which a slow [arrival] may already show.
 */
internal fun UiDevice.clickUntil(arrival: BySelector, what: String, target: () -> UiObject2?): UiObject2 =
    pollOnScreen(what) {
        target()?.click()
        wait(Until.findObject(arrival), ARRIVAL_TIMEOUT_MS)
    }

/**
 * [poll], whose timeout tells what the screen shows: the journeys run on a phone no one watches, and a timeout alone
 * does not tell on which screen a lost or misplaced click left them.
 */
internal fun <T : Any> UiDevice.pollOnScreen(what: String, find: () -> T?): T = try {
    poll(what, find)
} catch (timeout: IllegalStateException) {
    throw IllegalStateException("${timeout.message}, ${screenShown()}", timeout)
}

private fun UiDevice.screenShown(): String = try {
    val texts = findObjects(By.text(LABELED)).map { it.text }
    val descriptions = findObjects(By.desc(LABELED)).map { it.contentDescription }
    val labels = (texts + descriptions).distinct()
        .take(LABELS_REPORTED)
        .joinToString(" | ") { it.replace('\n', ' ').take(LABEL_LENGTH) }

    "the screen showing: $labels"
} catch (changing: StaleObjectException) {
    Log.d(LOG_TAG, "The screen changed while it was described", changing)
    "the screen changing"
}

/**
 * Calls [find] until it finds something, for what no selector describes alone. A screen that recomposes replaces its
 * objects, between the moment [find] finds one and the moment it reads or acts on it: [find] then runs again, so it
 * must find each object itself rather than use one found before.
 */
internal fun <T : Any> poll(what: String, find: () -> T?): T {
    val deadline = SystemClock.uptimeMillis() + CONTENT_TIMEOUT_MS
    var found = attempt(what, find)

    while (found == null) {
        check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for $what" }
        SystemClock.sleep(POLL_INTERVAL_MS)
        found = attempt(what, find)
    }

    return found
}

/**
 * Drags the profile up until [find] finds what it looks for. The header of a member with favourite novels, or a large
 * font, pushes the tab row and the pages below the screen; a slow drag scrolls the profile without a fling, its header
 * collapsing until the tabs stay at the top of the screen. Nothing is dragged before the profile shows.
 */
internal fun <T : Any> UiDevice.dragProfileUntil(what: String, find: () -> T?): T = poll(what) {
    find() ?: null.also {
        if (hasObject(PROFILE_AVATAR) || hasObject(PROFILE_QUOTES_TAB)) {
            val start = profileDragStart()

            swipe(displayWidth / 2, start, displayWidth / 2, start - displayHeight / DRAG_SHARE, DRAG_STEPS)
            waitForIdle()
        }
    }
}

/**
 * Where a drag of the profile starts: at three quarters of the screen, or above the tab row when it sits there, since
 * the row scrolls only sideways and a vertical drag on it moves nothing. The row is taller than its labels.
 */
private fun UiDevice.profileDragStart(): Int {
    val start = displayHeight * 3 / DRAG_SHARE
    val label = findObject(PROFILE_QUOTES_TAB)?.visibleBounds ?: return start
    val margin = label.height()

    return if (start in label.top - margin..label.bottom + margin) label.top - margin else start
}

/**
 * What [target] finds, scrolled into view in the row that [row] finds: in a large font, a row of tabs or of chips is
 * wider than the screen and scrolls sideways. Null while neither shows.
 */
internal fun UiDevice.findInRow(row: BySelector, target: BySelector): UiObject2? = findObject(target)
    ?: findObjects(row).minByOrNull { it.visibleBounds.height() }?.let { shown ->
        listOf(Direction.RIGHT, Direction.LEFT).firstNotNullOfOrNull { shown.scrollUntil(it, Until.findObject(target)) }
    }

/**
 * Runs [action] until it completes, with a result, again when it found nothing or the screen replaced what it acted
 * on: [action] finds what it acts on each time.
 */
internal fun <T : Any> retrying(what: String, action: () -> T?): T = poll(what, action)

private fun <T : Any> attempt(what: String, find: () -> T?): T? = try {
    find()
} catch (replaced: StaleObjectException) {
    Log.d(LOG_TAG, "Looking again for $what: the screen replaced it", replaced)
    null
}

/**
 * Presses back until [screen] shows, at most [BACK_PRESSES] times: a field may take the first press to close its
 * keyboard or its search. Each press waits for the screen first, since one press too many would leave the app.
 */
internal fun UiDevice.backTo(screen: BySelector, what: String) {
    repeat(BACK_PRESSES) {
        pressBack()

        if (wait(Until.hasObject(screen), BACK_ARRIVAL_MS)) return
    }

    error("Back did not return to $what")
}

/** The tab of the bottom bar that [label] names: the lowest match, since a screen may show the same word above it. */
internal fun UiDevice.tab(label: BySelector): UiObject2? = findObjects(label).maxByOrNull { it.visibleBounds.top }
