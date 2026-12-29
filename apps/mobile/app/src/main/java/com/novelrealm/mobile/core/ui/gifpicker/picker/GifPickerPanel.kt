package com.novelrealm.mobile.core.ui.gifpicker.picker

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.gif.GifRatioCache
import com.novelrealm.mobile.core.ui.gifpicker.grid.GifPickerSheet

private const val SHEET_HEIGHT = 0.88f

@Composable
internal fun GifPickerPanel(state: GifPickerUiState, onAction: (GifPickerAction) -> Unit,
    onPick: (GifResponse) -> Unit, exit: NrSheetExit) {
    materialAppearance().AdaptiveSheet(exit) {
        val pick by rememberUpdatedState(onPick)
        val dispatch by rememberUpdatedState(onAction)
        val handle = remember {
            { action: GifPickerAction ->
                if (action is GifPickerAction.Pick) {
                    val gif = action.gif

                    GifRatioCache.record(gif.url, gif.width.toFloat(), gif.height.toFloat())
                    pick(gif)
                } else {
                    dispatch(action)
                }
            }
        }

        SideEffect(Unit) { dispatch(GifPickerAction.Open) }
        GifPickerSheet(state, handle, Modifier.fillMaxHeight(SHEET_HEIGHT))
    }
}
