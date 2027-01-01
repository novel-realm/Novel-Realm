package com.novelrealm.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.novelrealm.mobile.app.attachment.AttachmentOwner
import com.novelrealm.mobile.app.attachment.AttachmentSources
import com.novelrealm.mobile.app.export.PostExport
import com.novelrealm.mobile.app.export.PostExportOwner
import com.novelrealm.mobile.app.root.AppRootAction
import com.novelrealm.mobile.app.root.AppRootScreen
import com.novelrealm.mobile.app.root.AppRootViewModel
import com.novelrealm.mobile.app.startup.keepSplashTheme
import com.novelrealm.mobile.app.startup.preparePrivateReading
import com.novelrealm.mobile.core.data.language.AppLocale
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.ui.startup.FirstDrawGate
import com.novelrealm.mobile.core.ui.startup.FirstDrawOwner
import com.novelrealm.mobile.feature.gallery.viewer.GalleryNavigation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), FirstDrawOwner, PostExportOwner, AttachmentOwner {

    // The same instance as the root screen's: both ask the ViewModel store of the activity, under the default key.
    private val rootViewModel: AppRootViewModel by viewModels { AppRootViewModel.Factory }

    private val app: NovelRealmApp?
        get() = application as? NovelRealmApp

    private var gate = FirstDrawGate(held = false)
    override val firstDrawGate: FirstDrawGate get() = gate


    // Below Android 13, and while no language is chosen, the system does not apply the app's language: the activity
    // takes it here, before its resources exist.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val reads = app?.appContainer?.startupReads

        // The files the first screens read are read off the main thread as the app starts: the content waits for
        // them, the splash kept meanwhile, rather than the main thread reading them. A launch normally finds them read.
        if (reads == null || reads.isDone) {
            show(savedInstanceState)
        } else {
            val held = holdDraws()

            lifecycleScope.launch {
                reads.await()
                show(savedInstanceState)
                held.release()
            }
        }
    }

    private fun show(savedInstanceState: Bundle?) {
        app?.appContainer?.basePreferences?.preparePrivateReading(restored = savedInstanceState != null)

        // A recreated activity carries the intent it was started with, whose notification was opened already.
        if (savedInstanceState == null) openNotification(intent)

        gate = FirstDrawGate(held = savedInstanceState == null && opensLibrary(intent))
        setContent { AppRootScreen() }

        lifecycleScope.launch {
            rootViewModel.uiState.map { it.themeMode }.distinctUntilChanged().collect(::keepSplashTheme)
        }

        gate.hold(findViewById(android.R.id.content)) {
            window.decorView.post { app?.onFirstFrame(restored = savedInstanceState != null) }
        }
    }

    /** Cancels the draws of the window, and so keeps the splash, until the hold is released. */
    private fun holdDraws(): HeldDraws {
        val content = findViewById<View>(android.R.id.content)
        val held = HeldDraws()

        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (held.released) content.viewTreeObserver.removeOnPreDrawListener(this)

                return held.released
            }
        })

        return held
    }

    private class HeldDraws {
        var released = false
            private set

        fun release() {
            released = true
        }
    }

    /** A plain launch of a signed-in reader opens on the library, which holds the splash until it can draw. */
    private fun opensLibrary(intent: Intent): Boolean = pushTargetOf(intent) == null && intent.data == null &&
        app?.appContainer?.sessionStore?.isAuthenticated?.value == true

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openNotification(intent)
    }

    // Back from the settings of Android, or from the request of the permission: the server learns what changed.
    override fun onResume() {
        super.onResume()
        app?.onAppVisible()
    }

    override val attachmentSources: AttachmentSources
        get() {
            val container = checkNotNull(app).appContainer

            return AttachmentSources(container.communityBooks.picks, container.novelPages, container.quoteRepository,
                container::cardStore)
        }

    override val postExport: PostExport
        get() {
            val container = checkNotNull(app).appContainer

            return PostExport(container.cardExport, GalleryNavigation.PostExport(container.cardMediaRepository))
        }

    private fun openNotification(intent: Intent) {
        pushTargetOf(intent)?.let { target -> rootViewModel.onAction(AppRootAction.OpenNotification(target)) }
    }
}
