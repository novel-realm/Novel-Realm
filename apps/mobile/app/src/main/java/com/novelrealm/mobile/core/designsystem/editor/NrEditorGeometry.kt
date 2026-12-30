package com.novelrealm.mobile.core.designsystem.editor

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.Typography
import com.novelrealm.mobile.core.designsystem.theme.toolName

/** The tools keep their room as the preview shrinks on a short screen. */
object NrEditorGeometry {
    val openingFoot = 169.dp
    val openingCorner = 50.dp
    val toolRise = 40.dp
    val stageTop = NrSize.row + NrSpace.xs
    val stageInset = 17.5.dp
    val stageMinimum = 160.dp

    /** How far under the status bar a tall sheet stops, for the bar of the room to stay in sight. */
    val sheetTop = 68.dp
    val dragSlop = 6.dp
    val panelHeight = 226.dp
    val panelMinimum = 120.dp
    val panelGap = 13.dp
    val toolRow = 40.dp

    /** The rows of a page with no tiles above them have more room. */
    val roomySlider = 42.dp
    val roomyColors = 48.dp

    val rowGap = 9.dp
    val dockGap = 5.dp
    val dockIcon = 44.dp
    val dockLabel = Typography.toolName.lineHeight
    val correctionHeight = 190.dp
    val correctionSize = 18.sp
    val correctionLine = 27.sp
}
