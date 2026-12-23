package com.novelrealm.mobile.core.ui.image

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

/**
 * An image of the network over the whole of its place, which is never left blank: the spinner stands there while the
 * image is on its way, and a broken image once it failed.
 */
@Composable
fun RemoteImage(url: String?, description: String?, modifier: Modifier = Modifier) {
    var state by remember(url) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }

    Box(modifier, Alignment.Center) {
        AsyncImage(url, description, Modifier.fillMaxSize(), onState = { state = it }, contentScale = ContentScale.Fit)

        when (state) {
            is AsyncImagePainter.State.Loading -> NrLoadingFooter()
            is AsyncImagePainter.State.Error -> BrokenImage()
            else -> Unit
        }
    }
}

/** What stands in the place of an image that failed to load. */
@Composable
fun BrokenImage(modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    NrIcon(NrIconSpec(Icons.Outlined.BrokenImage, stringResource(R.string.ui_image_unavailable_description)),
        modifier.size(NrSize.iconState), tint)
}
