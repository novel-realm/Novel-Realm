package com.novelrealm.baselineprofile.member

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import com.novelrealm.baselineprofile.journey.TEXT_FIELD
import com.novelrealm.baselineprofile.journey.backTo
import com.novelrealm.baselineprofile.journey.clickUntil
import java.util.regex.Pattern

private val BLOCKED_MEMBERS: BySelector = By.text(Pattern.compile("Aucun membre bloqué.*|Débloquer", Pattern.DOTALL))

/**
 * A screen of the settings: the row of its parent that opens it, a label proving its content has shown, whether it
 * holds more than a screen, and the row of a choice dialog to open and close unchanged.
 */
enum class SettingsPage(
    val entry: BySelector,
    val content: BySelector,
    val scrolls: Boolean = false,
    val choice: BySelector? = null,
) {
    // The categories, by the subtitles of their rows: some of their titles name other screens too.
    Appearance(By.text("Thème, langue, format de date"), By.text("Noir pur"), choice = By.text("Format de date")),
    Account(By.text("Profil, mot de passe, session"), By.text("Changer le mot de passe")),
    Downloads(By.text("Wi-Fi, suppression, téléchargement automatique"), By.text("Télécharger uniquement en Wi-Fi")),
    Notifications(By.text("Bibliothèque, publications, abonnés, messages"), By.text("Autoriser les notifications")),
    Storage(By.text("Synchronisation, stockage, téléchargements"), By.text("Stockage interne")),
    Privacy(By.text("Profil privé, visibilité, messages"), By.text("Profil privé")),
    Advanced(By.text("Batterie, réseau, base de données"), By.text("Activité en arrière-plan")),
    About(By.text("À propos"), By.text("Licences open source")),

    BlockedMembers(By.text("Membres bloqués"), BLOCKED_MEMBERS),
    Licenses(By.text("Licences open source"), By.text("An Eruption of Vesuvius")),
    LicenseText(By.text("AndroidX · annotation"), By.textContains("Apache License"), scrolls = true),
}

private val SETTINGS_BUTTON: BySelector = By.desc("Paramètres")
private val SETTINGS_SEARCH: BySelector = By.desc("Rechercher")

private val SETTINGS_LIST: BySelector = SettingsPage.Appearance.entry

/** The title of the list, in sight however far the list has scrolled to reach a category. */
internal val SETTINGS_TITLE: BySelector = By.text("Paramètres")

private const val SEARCH_QUERY = "notif"
private val SEARCH_FOUND: BySelector = By.text("Notifications > Sur cet appareil")

fun UiDevice.openSettings() {
    enter(SETTINGS_BUTTON, SETTINGS_TITLE, "More")
    enter(SETTINGS_TITLE, SETTINGS_LIST, "the settings")
}

fun UiDevice.closeSettings() {
    backTo(By.text("File de téléchargement"), "More")
    backTo(PROFILE_HEADER, "the profile, the settings closed")
}

fun UiDevice.openSettingsPage(page: SettingsPage) {
    enter(page.entry, page.content, "the settings page $page")
}

fun UiDevice.browseSettingsPage(page: SettingsPage) {
    if (page.scrolls) flingThrough("the settings page $page")

    page.choice?.let { peekChoice(it, "the settings page $page") }
}

fun UiDevice.closeSettingsPage(parent: BySelector) {
    backTo(parent, "the settings, the page closed")
}

fun UiDevice.searchSettings() {
    clickUntil(TEXT_FIELD, "the search of the settings") { findObject(SETTINGS_SEARCH) }.text = SEARCH_QUERY
    enter(SEARCH_FOUND, SettingsPage.Notifications.content, "the category the search finds")
}
