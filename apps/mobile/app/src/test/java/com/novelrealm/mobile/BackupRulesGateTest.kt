package com.novelrealm.mobile

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

private val XML_FOLDER = File("src/main/res/xml")
private val SOURCES = File("src/main/java")

/** Where a store of the app goes when Android copies the app: to the cloud backup, and to a new phone beside it. */
private enum class Copied(val cloud: Boolean, val transfer: Boolean) {
    Everywhere(cloud = true, transfer = true),
    ToANewPhone(cloud = false, transfer = true),
    Never(cloud = false, transfer = false),
}

/** Every file and folder the app writes in a place Android copies, as the rules name it. */
private val STORES = mapOf(
    "sharedpref:novelrealm_prefs.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_settings_<profile>.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_erasures.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_gif_favorites.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_own_avatar.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_own_banner.xml" to Copied.Everywhere,
    "sharedpref:novelrealm_release.xml" to Copied.Everywhere,
    "sharedpref:reaction_frequency.xml" to Copied.Everywhere,
    "sharedpref:reader-recents.xml" to Copied.Everywhere,
    "sharedpref:app-language.xml" to Copied.Everywhere,
    "sharedpref:feed.xml" to Copied.Everywhere,
    "file:downloads_pending_deletion.json" to Copied.Everywhere,
    "file:downloads" to Copied.ToANewPhone,
    "file:messaging" to Copied.ToANewPhone,
    "external:covers" to Copied.ToANewPhone,
    "root:app_webview" to Copied.ToANewPhone,
    "file:composer" to Copied.Never,
    "sharedpref:novelrealm_token.xml" to Copied.Never,
    "sharedpref:novelrealm_session.xml" to Copied.Never,
    "sharedpref:novelrealm_push.xml" to Copied.Never,
    "sharedpref:novelrealm_installation.xml" to Copied.Never,
    "database:profiles" to Copied.Never,
)

private val PREFERENCE_CALL = Regex("""getSharedPreferences\(\s*("[^"]+"|\w+)""")
private val FOLDER_CALL = Regex("""File\([\w.]*(?:filesDir|\.files|FilesDir\(null\)), ("[^"]+"|[\w.]+)""")

/**
 * What Android copies of the app, one list for the rules of Android 12 and later and those of Android 11 and earlier:
 * the cloud backup holds 25 MB per app and past it the whole backup fails, so what may grow stays out, and so does
 * what names this phone alone. A store the list does not name fails here, rather than leave with the backup unseen.
 */
class BackupRulesGateTest {

    private fun excludes(file: String, section: String?): Set<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(XML_FOLDER, file))
        val root = section?.let { document.getElementsByTagName(it).item(0) as Element } ?: document.documentElement
        val rules = root.getElementsByTagName("exclude")

        return (0 until rules.length).map { rules.item(it) as Element }
            .map { "${it.getAttribute("domain")}:${it.getAttribute("path")}" }
            .toSet()
    }

    @Test
    fun theRulesLeaveOutTheStoresTheListSaysAndNameNoOther() {
        val cloud = STORES.filterValues { !it.cloud }.keys
        val transfer = STORES.filterValues { !it.transfer }.keys

        assertEquals(cloud, excludes("data_extraction_rules.xml", "cloud-backup"))
        assertEquals(cloud, excludes("backup_rules.xml", null))
        assertEquals(transfer, excludes("data_extraction_rules.xml", "device-transfer"))
    }

    @Test
    fun everyStoreTheAppOpensIsInTheList() {
        val sources = SOURCES.walk().filter { it.extension == "kt" }.map(File::readText).toList()
        val opened = sources.flatMap { text ->
            named(PREFERENCE_CALL, text, sources).map { "sharedpref:$it.xml" } +
                named(FOLDER_CALL, text, sources).map { "file:$it" }
        }

        assertEquals(emptyList<String>(), opened.filterNot { it in STORES }.distinct())
        assertEquals(listOf("file:composer", "sharedpref:novelrealm_session.xml"),
            listOf("file:composer", "sharedpref:novelrealm_session.xml").filter { it in opened })
    }

    /** The names [call] opens in [text], a constant read where one of the [sources] declares it, [text] first. */
    private fun named(call: Regex, text: String, sources: List<String>): List<String> =
        call.findAll(text).map { it.groupValues[1] }.mapNotNull { name ->
            val constant = Regex("""const val ${name.substringAfterLast('.')} = "([^"]+)"""")

            if (name.startsWith('"')) name.trim('"') else
                (listOf(text) + sources).firstNotNullOfOrNull { constant.find(it)?.groupValues?.get(1) }
        }.toList()
}
