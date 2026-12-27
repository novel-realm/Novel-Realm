// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/components/MangaToolbar.kt
// and the alphas of its title and background in app/src/main/java/eu/kanade/presentation/manga/MangaScreen.kt.
// Modified for Novel Realm: the bar of the Nr* kit.
package com.novelrealm.mobile.feature.novel.bars

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.appbar.AppBarTitle
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.color.NrPigment

/**
 * Mihon's bar of a manga: clear over the header and its backdrop while the header is at the top of the [list], then
 * the colour of the page and the [title] once the list scrolls; with the header beside the list, [list] null, the
 * title shows from the start.
 */
@Composable
internal fun NovelPageBar(title: String?, list: LazyListState?, navigateUp: () -> Unit,
    actions: @Composable RowScope.() -> Unit) {
    val first by remember(list) { derivedStateOf { list != null && list.firstVisibleItemIndex == 0 } }
    val scrolled by remember(list) { derivedStateOf { list != null && list.firstVisibleItemScrollOffset > 0 } }
    // The fades are read while drawing, so that their frames redraw the bar without composing it again.
    val titleAlpha = animateFloatAsState(if (first) 0f else 1f, label = "title")
    val surfaceAlpha = animateFloatAsState(if (!first || scrolled) 1f else 0f, label = "bar")
    val chrome = pageChromeColor()

    AppBar(titleContent = { AppBarTitle(title, Modifier.graphicsLayer { alpha = titleAlpha.value }) },
        Modifier.drawBehind { drawRect(chrome.copy(alpha = surfaceAlpha.value)) },
        AppBarOptions(navigateUp = navigateUp, backgroundColor = NrPigment.transparent, actions = actions))
}
