package com.novelrealm.mobile.app.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.dialog.NrDialog
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import java.io.File

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

/** The authority of the FileProvider of the manifest, which hands the downloaded APK to the installer. */
private const val UPDATES_AUTHORITY_SUFFIX = ".updates"

/**
 * The update prompt over the whole app, sign-in screens included: an app too old for the server must still learn
 * that it has to update. Nothing shows while the app is up to date.
 */
@Composable
fun AppUpdatePanel(
    modifier: Modifier = Modifier,
    viewModel: AppUpdateViewModel = viewModel(factory = AppUpdateViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pendingInstall = uiState.pendingInstall

    ReloadEffect { viewModel.onAction(AppUpdateAction.Returned) }

    SideEffect(pendingInstall) {
        if (pendingInstall != null) {
            openInstaller(context, File(pendingInstall))
            viewModel.onAction(AppUpdateAction.InstallerOpened)
        }
    }

    val offer = uiState.offer ?: return

    AppUpdateDialog(offer = offer, download = uiState.download, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
internal fun AppUpdateDialog(
    offer: UpdateOffer,
    download: UpdateDownload,
    onAction: (AppUpdateAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val putOff = { onAction(AppUpdateAction.Dismiss) }
    // During the download only the button puts the update off: a touch beside the prompt must not lose what came in.
    val closesOutside = !offer.required && download !is UpdateDownload.Running
    val title = if (offer.required) R.string.app_update_required_title else R.string.app_update_available_title

    NrDialog(stringResource(title), putOff.takeIf { closesOutside }, modifier) {
        AppUpdateMessage(offer, download)
        AppUpdatePrimaryButton(download, onAction)

        offer.notesUrl?.let { notes ->
            NrButton(NrButtonSpec(stringResource(R.string.app_update_whats_new_title), NrButtonKind.Secondary),
                { uriHandler.openUri(notes) }, Modifier.fillMaxWidth())
        }

        if (!offer.required) {
            NrButton(NrButtonSpec(stringResource(R.string.app_update_later_label), NrButtonKind.Text),
                putOff, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AppUpdateMessage(offer: UpdateOffer, download: UpdateDownload) {
    val colors = MaterialTheme.colorScheme

    NrText(NrTextRole.Secondary, stringResource(R.string.app_update_version_available_message, offer.version,
        offer.installedVersion))

    if (offer.required) {
        NrText(NrTextRole.Secondary, stringResource(R.string.app_update_unsupported_message),
            options = NrTextOptions(color = colors.error))
    }

    when (download) {
        UpdateDownload.Idle -> Unit
        is UpdateDownload.Running -> NrProgress(download.progress?.let { value -> { value } }, Modifier.fillMaxWidth())
        is UpdateDownload.Ready -> NrText(NrTextRole.Detail, stringResource(R.string.app_update_downloaded_message),
            options = NrTextOptions(color = colors.onSurfaceVariant))
        is UpdateDownload.Failed -> NrText(NrTextRole.Detail, download.message.resolve(),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, NrTextOptions(color = colors.error))
    }
}

@Composable
private fun AppUpdatePrimaryButton(download: UpdateDownload, onAction: (AppUpdateAction) -> Unit) {
    val label = when (download) {
        UpdateDownload.Idle -> R.string.app_update_install_label
        is UpdateDownload.Running -> R.string.app_update_downloading_state
        is UpdateDownload.Ready -> R.string.app_update_installing_label
        is UpdateDownload.Failed -> R.string.common_retry
    }

    val state = if (download is UpdateDownload.Running) NrButtonStatus.Disabled else NrButtonStatus.Ready

    NrButton(NrButtonSpec(stringResource(label), state = state, icon = Icons.Filled.SystemUpdate), {
        when (download) {
            UpdateDownload.Idle, is UpdateDownload.Failed -> onAction(AppUpdateAction.Download)
            is UpdateDownload.Ready -> onAction(AppUpdateAction.Install)
            is UpdateDownload.Running -> Unit
        }
    }, Modifier.fillMaxWidth())
}

/**
 * Hands the APK to the installer of Android, which asks the user to confirm and, the first time, to allow this app to
 * install apps. Without an installer, which a device always has, the prompt stays and offers "Installer" again.
 */
private fun openInstaller(context: Context, apk: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + UPDATES_AUTHORITY_SUFFIX, apk)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, APK_MIME_TYPE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // The prompt keeps its "Installer" button.
    }
}
