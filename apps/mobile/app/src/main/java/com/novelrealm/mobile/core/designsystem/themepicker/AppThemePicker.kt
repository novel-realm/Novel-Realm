// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.themepicker

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private val PreviewWidth = 114.dp

@Composable
fun AppThemePicker(choice: PaletteOptions, onSelect: (ThemePalette) -> Unit, modifier: Modifier = Modifier,
    appearance: NrAppearance = materialAppearance()) {
    val banner = choice.seed != null
    val themes = remember(banner) { ThemePalette.available(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, banner) }
    val selected = choice.theme.takeIf { it in themes } ?: ThemePalette.DEFAULT
    val list = rememberLazyListState(initialFirstVisibleItemIndex = themes.indexOf(selected))

    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodyMedium
    val labels = themes.associateWith { stringResource(it.label) }
    val columnWidth = remember(labels, measurer, labelStyle, density) {
        val words = labels.values.flatMap { it.split(' ', '-') }
        val widest = words.maxOf { measurer.measure(it, labelStyle, maxLines = 1).size.width }
        maxOf(PreviewWidth, with(density) { widest.toDp() })
    }

    LazyRow(modifier.selectableGroup(), state = list, contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(themes, key = { it.id }) { theme ->
            val active = theme == selected
            Column(Modifier.width(columnWidth).selectable(active, role = Role.RadioButton) { onSelect(theme) }
                .padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val preview = NrAppearance(appearance.dark, appearance.motion, choice.copy(theme = theme))
                NovelRealmTheme(preview) { AppThemePreviewItem(active, Modifier.width(PreviewWidth)) }
                Spacer(Modifier.height(8.dp))
                Text(labels.getValue(theme), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, minLines = 2,
                    style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
