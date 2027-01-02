package com.novelrealm.mobile.core.sitenetwork.checks

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.data.extension.manager.ExtensionFiles
import com.novelrealm.mobile.core.data.novellookup.toDomainNovel
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.di.AppContainer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Controlled LNReader sources use the actual client, hidden WebView, site checks and local reading database. */
open class SiteCheckTestbed(private val observer: CoroutineDispatcher) {
    protected companion object {
        const val SEARCH = "/search"
        const val BOOK = "/book"
        const val CHAPTER = "/chapter"
        const val TITLE = "Moon"
        const val SCREEN_TIMEOUT_MILLIS = 5_000L
        val JOURNEY_TIMEOUT = 25.seconds
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    protected val models = mutableListOf<ViewModel>()
    protected val prompts = CopyOnWriteArrayList<String>()
    private lateinit var context: CheckContext
    protected lateinit var app: AppContainer
        private set

    protected lateinit var sites: List<CheckSite>
        private set

    protected val first get() = sites.first()

    protected fun journey(count: Int = 1, check: suspend CoroutineScope.() -> Unit) = runBlocking {
        context = CheckContext(compose.activity.applicationContext, folder.root)
        app = AppContainer(context)

        val files = ExtensionFiles(app.folders.noBackup.resolve("repositories/installed"))

        sites = (1..count).map { CheckSite(it, files) }

        withTimeout(JOURNEY_TIMEOUT) {
            app.foreground.onActivityStarted(compose.activity)
            app.database.profiles.open(ProfileKey.Local)
            app.extensionIndexRepository.current()
            app.sourcePreferences.enabledLanguages.set(setOf("en"))
            app.sourcePreferences.pinnedSources.set(sites.map { it.id.toString() }.toSet())
            app.sourcePreferences.migrationSources.set(sites.map { it.id })
            app.database.sourceRepository.subscribeAll().first { rows ->
                sites.all { site -> rows.any { it.id == site.id } }
            }

            app.appScope.launch(observer) {
                app.memberCheckStore.shown.filterNotNull().collect { prompts += it.check.url.encodedPath }
            }

            check()
        }
    }

    @After
    fun close() = runBlocking {
        models.forEach { it.viewModelScope.cancel() }

        if (::sites.isInitialized) sites.forEach { it.close() }

        if (::app.isInitialized) {
            app.memberCheckStore.shown.value?.leave()
            app.appScope.coroutineContext[Job]?.cancelAndJoin()
            app.database.profiles.close()
            app.siteNetwork.client.cache?.close()
        }

        if (::context.isInitialized) context.clearPreferences()
    }

    protected suspend fun pass(path: String, site: CheckSite = first) {
        val page = app.memberCheckStore.shown.filterNotNull().first()

        assertEquals(site.host, page.check.url.host)
        assertEquals(path, page.check.url.encodedPath)
        site.allowed.add(path)
        page.onPage(page.check.url.toString(), "<p>Moon</p>")
    }

    protected suspend fun novel() =
        app.interactors.networkToLocalNovel(SNovel(BOOK, TITLE).toDomainNovel(first.id))
}

/** A separate profile, extension directory and preferences for each journey. */
private class CheckContext(base: Context, private val root: File) : ContextWrapper(base) {
    private val preferences = ConcurrentHashMap.newKeySet<String>()

    override fun getApplicationContext(): Context = this

    override fun getDatabasePath(name: String): File = root.resolve(name)

    override fun getNoBackupFilesDir(): File = root.resolve("private").apply { mkdirs() }

    override fun getFilesDir(): File = root.resolve("files").apply { mkdirs() }

    override fun getCacheDir(): File = root.resolve("cache").apply { mkdirs() }

    override fun getExternalFilesDir(type: String?): File = filesDir

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        super.getSharedPreferences("${root.name}-$name".also(preferences::add), mode)

    fun clearPreferences() = preferences.forEach { deleteSharedPreferences(it) }
}
