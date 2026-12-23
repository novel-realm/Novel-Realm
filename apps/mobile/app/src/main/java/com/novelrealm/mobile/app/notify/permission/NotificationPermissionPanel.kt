package com.novelrealm.mobile.app.notify.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Asks Android for the permission to notify, from Android 13 on, once [canAsk]: the root lets it once signed in, so
 * that the request follows the sign-in, and never over the update prompt. Only an answer settles the request: a window
 * the user never saw is asked again. Back in the app, the server learns of the answer with the state of the channels.
 */
@Composable
fun NotificationPermissionPanel(
    canAsk: Boolean,
    viewModel: NotificationPermissionViewModel = viewModel(factory = NotificationPermissionViewModel.Factory),
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onAction(NotificationPermissionAction.Answered)
    }

    // A rotation keeps the window of Android and its answer: the request does not go twice.
    var launched by rememberSaveable { mutableStateOf(false) }
    val shouldAsk = canAsk && uiState.due && !launched && !isGranted(context)

    SideEffect(shouldAsk) {
        if (shouldAsk) {
            launched = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun isGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
