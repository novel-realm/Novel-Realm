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
package com.novelrealm.mobile.core.designsystem.appbar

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
import androidx.compose.ui.platform.LocalDensity
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

/** A clear bar above a scrolling header. With a side-by-side header the title stays visible. */
@Composable
internal fun NrCoverBar(title: String?, list: LazyListState?, navigateUp: () -> Unit,
    actions: @Composable RowScope.() -> Unit) {
    val threshold = with(LocalDensity.current) { NrSize.bar.roundToPx() }
    val filled by remember(list) { derivedStateOf { list == null || list.canScrollBackward } }
    val named by remember(list, threshold) {
        derivedStateOf {
            list == null || list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset >= threshold
        }
    }

    val motion = platformMotion()
    val titleAlpha = animateFloatAsState(if (named) 1f else 0f, motion.effect(), label = "title")
    val surfaceAlpha = animateFloatAsState(if (filled) 1f else 0f, motion.effect(), label = "bar")
    val chrome = pageChromeColor()

    AppBar(titleContent = { AppBarTitle(title, Modifier.graphicsLayer { alpha = titleAlpha.value }) },
        Modifier.drawBehind { drawRect(chrome.copy(alpha = surfaceAlpha.value)) },
        AppBarOptions(navigateUp = navigateUp, backgroundColor = NrPigment.transparent, actions = actions))
}
