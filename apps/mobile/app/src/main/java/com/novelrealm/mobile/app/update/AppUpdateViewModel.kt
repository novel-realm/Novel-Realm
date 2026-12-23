package com.novelrealm.mobile.app.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.release.ReleaseRepository
import com.novelrealm.mobile.core.data.release.ReleaseStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val CHECK_INTERVAL = 3.hours

/**
 * Asks the server which release it runs, and offers it when it is newer than the app: when the app comes to the
 * screen, at most every [CHECK_INTERVAL] unless the last answer failed, and from the settings. The APK is downloaded
 * on request, then handed to the installer of Android, which checks that it carries the signature of the installed
 * app. A failed check stays silent unless the member asked for it: the app works without it.
 */
class AppUpdateViewModel(
    private val releaseRepository: ReleaseRepository,
    private val releaseStore: ReleaseStore,
) : ViewModel() {

    private val mutableState = MutableStateFlow(AppUpdateUiState())
    val uiState: StateFlow<AppUpdateUiState> = mutableState.asStateFlow()

    private var checking: Job? = null
    private var downloading: Job? = null

    fun onAction(action: AppUpdateAction) {
        when (action) {
            AppUpdateAction.Returned -> if (isCheckDue()) check(asked = false)
            AppUpdateAction.Download -> download()
            AppUpdateAction.Install -> mutableState.update { state ->
                state.copy(pendingInstall = (state.download as? UpdateDownload.Ready)?.apkPath)
            }

            AppUpdateAction.InstallerOpened -> mutableState.update { it.copy(pendingInstall = null) }
            AppUpdateAction.Check -> if (mutableState.value.check != UpdateCheck.RUNNING) check(asked = true)
            AppUpdateAction.Dismiss -> dismiss()
        }
    }

    private fun download() {
        val offer = mutableState.value.offer ?: return

        if (mutableState.value.download is UpdateDownload.Running) return

        val putOff = downloading

        mutableState.update { it.copy(download = UpdateDownload.Running(progress = null)) }
        downloading = viewModelScope.launch {
            putOff?.join()

            val result = releaseRepository.downloadApk(offer.apkUrl, offer.version) { progress ->
                mutableState.update {
                    if (it.download is UpdateDownload.Running) it.copy(download = UpdateDownload.Running(progress))
                    else it
                }
            }

            mutableState.update { state ->
                when (result) {
                    is ApiResult.Success -> state.copy(
                        download = UpdateDownload.Ready(result.data.path),
                        pendingInstall = result.data.path,
                    )

                    is ApiResult.Error -> state.copy(download = UpdateDownload.Failed(result.toUiText()))
                }
            }
        }
    }

    /** A result the settings still show is checked again too: a release can have come out since. */
    private fun isCheckDue(): Boolean {
        val state = mutableState.value

        return checking?.isActive != true && state.download !is UpdateDownload.Running &&
            (state.check != UpdateCheck.IDLE || !releaseRepository.answeredWithin(CHECK_INTERVAL))
    }

    /** The one check of the app. One [asked] by the member also offers the release they had put off. */
    private fun check(asked: Boolean) {
        checking?.cancel()

        if (asked) mutableState.update { it.copy(check = UpdateCheck.RUNNING) }

        checking = viewModelScope.launch {
            val latest = releaseRepository.latest()

            when (latest) {
                is ApiResult.Success -> {
                    val putOff = releaseStore.dismissedVersion().takeUnless { asked }
                    val offer = updateOffer(latest.data, releaseRepository.installedVersion, putOff)

                    mutableState.update { it.afterCheck(offer, asked) }
                }

                is ApiResult.Error -> mutableState.update { it.afterFailedCheck(asked) }
            }
        }
    }

    /** Stops all that could bring the offer back, the check that is running as well as the download. */
    private fun dismiss() {
        val offer = mutableState.value.offer ?: return

        if (offer.required) return

        checking?.cancel()
        downloading?.cancel()
        releaseStore.dismiss(offer.version)
        mutableState.update { AppUpdateUiState() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                AppUpdateViewModel(container.releaseRepository, container.releaseStore)
            }
        }
    }
}
