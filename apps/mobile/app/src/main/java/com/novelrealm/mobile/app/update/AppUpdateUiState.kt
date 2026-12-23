package com.novelrealm.mobile.app.update

import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.client.model.LatestReleaseResponse

/** The update prompt: the release the server offers when it is newer than the app, and the download of its APK. */
data class AppUpdateUiState(
    val offer: UpdateOffer? = null,
    val download: UpdateDownload = UpdateDownload.Idle,
    /** The APK to hand to the installer of Android, once: the panel opens the installer, then reports it. */
    val pendingInstall: String? = null,
    val check: UpdateCheck = UpdateCheck.IDLE,
)

/** A check asked from the settings; one that finds a release shows its offer and goes back to [IDLE]. */
enum class UpdateCheck { IDLE, RUNNING, UP_TO_DATE, FAILED }

/**
 * The state once a check found [found], or no release to offer: an offer already shown keeps its download, and learns
 * whether it became required. Only a check [asked] from the settings says that the app is up to date, which a later
 * one confirms.
 */
internal fun AppUpdateUiState.afterCheck(found: UpdateOffer?, asked: Boolean = true): AppUpdateUiState = when {
    found == null && (asked || check == UpdateCheck.UP_TO_DATE) -> copy(check = UpdateCheck.UP_TO_DATE)
    found == null -> copy(check = UpdateCheck.IDLE)
    offer?.version == found.version -> copy(offer = found, check = UpdateCheck.IDLE)
    download is UpdateDownload.Running -> copy(check = UpdateCheck.IDLE)
    else -> copy(offer = found, download = UpdateDownload.Idle, check = UpdateCheck.IDLE)
}

/** An automatic check that failed says nothing, but no longer lets the settings claim that the app is up to date. */
internal fun AppUpdateUiState.afterFailedCheck(asked: Boolean): AppUpdateUiState = when {
    asked -> copy(check = UpdateCheck.FAILED)
    check == UpdateCheck.UP_TO_DATE -> copy(check = UpdateCheck.IDLE)
    else -> this
}

/**
 * A release newer than the app. [required] when the server no longer serves the version of the app: the prompt then
 * offers no "later".
 */
data class UpdateOffer(
    val version: String,
    val installedVersion: String,
    val apkUrl: String,
    val notesUrl: String?,
    val required: Boolean,
)

sealed interface UpdateDownload {

    data object Idle : UpdateDownload

    /** [progress] from 0 to 1, or null while the size is unknown. */
    data class Running(val progress: Float?) : UpdateDownload

    data class Ready(val apkPath: String) : UpdateDownload

    data class Failed(val message: UiText) : UpdateDownload
}

/**
 * The offer of [latest] to an app of [installedVersion], or null when there is none to make: the server runs no
 * release, the app is a development build, the app is up to date, or the user put this release off and it is not
 * required.
 */
fun updateOffer(latest: LatestReleaseResponse, installedVersion: String, dismissedVersion: String?): UpdateOffer? =
    newerRelease(latest, installedVersion)?.takeIf { offer -> offer.required || offer.version != dismissedVersion }

private fun newerRelease(latest: LatestReleaseResponse, installedVersion: String): UpdateOffer? {
    val installed = parseVersion(installedVersion)
    val version = latest.version?.takeIf { installed != null && isNewer(it, than = installed) }
    val apkUrl = latest.apkUrl

    if (installed == null || version == null || apkUrl == null) return null

    val minimum = latest.minimumVersion?.let(::parseVersion)
    val required = minimum != null && compareVersions(installed, minimum) < 0

    return UpdateOffer(version, installedVersion, apkUrl, latest.notesUrl, required)
}

private fun isNewer(version: String, than: List<Int>): Boolean =
    parseVersion(version)?.let { offered -> compareVersions(offered, than) > 0 } == true

/** The three numbers of major.minor.patch, or null for another form, such as the "dev" of a development build. */
internal fun parseVersion(version: String): List<Int>? =
    version.trim().split('.').mapNotNull(String::toIntOrNull).takeIf { parts -> parts.size == VERSION_PARTS }

internal fun compareVersions(left: List<Int>, right: List<Int>): Int =
    left.zip(right).map { (a, b) -> a.compareTo(b) }.firstOrNull { it != 0 } ?: 0

private const val VERSION_PARTS = 3
