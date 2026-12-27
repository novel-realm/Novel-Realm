// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.appbar

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation

@Composable
fun AppBarTitle(title: String?, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier) {
        title?.let { Text(it, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        subtitle?.let {
            Text(it, Modifier.basicMarquee(repeatDelayMillis = 2_000), maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
data class AppBarOptions(val navigateUp: (() -> Unit)? = null, val actions: @Composable RowScope.() -> Unit = {},
    val scrollBehavior: TopAppBarScrollBehavior? = null, val windowInsets: WindowInsets? = null,
    val backgroundColor: Color? = null, val isActionMode: Boolean = false,
    val navigationIcon: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack, val contentColor: Color? = null,
    val navigationLabel: String? = null) {
    /** « Fermer » and a cross in place of the back arrow, when [closing]. */
    @Composable
    fun closing(closing: Boolean): AppBarOptions =
        if (closing) copy(navigationIcon = Icons.Rounded.Close,
            navigationLabel = stringResource(R.string.common_close)) else this
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBar(title: String?, modifier: Modifier = Modifier, options: AppBarOptions = AppBarOptions(),
    subtitle: String? = null) {
    AppBar(titleContent = { AppBarTitle(title, subtitle = subtitle) }, modifier = modifier, options = options)
}

/** What a bar keeps clear above it, and a page whose picture runs under its bar as well. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun appBarInsets(): WindowInsets =
    TopAppBarDefaults.windowInsets.union(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBar(titleContent: @Composable () -> Unit, modifier: Modifier = Modifier, options: AppBarOptions =
    AppBarOptions()) {
    val windowInsets = options.windowInsets ?: appBarInsets()
    val resting = options.backgroundColor ?: if (options.isActionMode) {
        MaterialTheme.colorScheme.surfaceColorAtElevation(NrElevation.bar)
    } else pageChromeColor()

    // The bar keeps its colour when content scrolls under it: the owner wants no tint there, only the selection's.
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = resting, scrolledContainerColor = resting,
        navigationIconContentColor = options.contentColor ?: Color.Unspecified,
        titleContentColor = options.contentColor ?: Color.Unspecified,
        actionIconContentColor = options.contentColor ?: Color.Unspecified)

    TintStatusBar(resting)
    TopAppBar(title = titleContent, modifier = modifier, navigationIcon = {
        options.navigateUp?.let { navigate ->
            val button = if (options.isActionMode) {
                NrIconButtonSpec(stringResource(R.string.kit_selection_exit_description), Icons.Rounded.Close)
            } else {
                val label = options.navigationLabel ?: stringResource(R.string.common_back)

                NrIconButtonSpec(label, options.navigationIcon)
            }

            NrIconButton(button, navigate)
        }
    }, actions = options.actions, windowInsets = windowInsets, scrollBehavior = options.scrollBehavior, colors = colors)
}

/** Paints the status bar strip of the frame in the bar's colour, which reaches under it as Mihon's does. */
@Composable
private fun TintStatusBar(color: Color) {
    val tint = LocalStatusBarTint.current ?: return
    val current by rememberUpdatedState(color)
    val owner = remember { Any() }

    LaunchedEffect(tint, owner) { snapshotFlow { current }.collect { tint.paint(it, owner) } }
    DisposableEffect(tint, owner) { onDispose { tint.release(owner) } }
}
