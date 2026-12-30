package com.novelrealm.mobile.core.ui.viewer

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

private const val PNG = "image/png"

// Android 8 and 9 require storage permission. A single download can fall back to a file picker,
// but a batch needs gallery access.
@Composable
internal fun rememberDownload(filename: () -> String?, cancel: () -> Unit = {}, save: (Uri?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest = rememberUpdatedState(save)
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PNG)) {
        if (it != null) latest.value(it) else cancel()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) latest.value(null) else filename()?.let { document.launch(it) } ?: cancel()
    }

    return remember(permission, context) {
        {
            val granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || ContextCompat.checkSelfPermission(context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

            if (granted) latest.value(null) else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}
