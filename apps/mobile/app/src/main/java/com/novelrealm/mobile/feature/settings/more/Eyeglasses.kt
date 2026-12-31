// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
// Material Symbols Rounded eyeglasses_2 v329, Copyright Google LLC, Apache License 2.0.
package com.novelrealm.mobile.feature.settings.more

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

private const val VIEWPORT = 960f

internal val eyeglasses: ImageVector by lazy {
    val path = "M218 640q-42 0-75.5-27T100 544L71 410h-4q-17 2-29.5-9T23 373q-2-17 9.5-29T61 330q62-5 108-7.5t8" +
        "4-2.5q65 0 105 6t72 21q14 7 26.5 10t23.5 3q11 0 21.5-3t24.5-9q33-15 76-21.5t114-6.5q46 0 97 2.5" +
        "t87 6.5q17 2 28 14t9 29q-2 17-14 28t-29 9h-4l-30 136q-9 42-42 68.5T743 640h-89q-42 0-74-25.5T53" +
        "8 549l-27-107h-61l-27 107q-11 41-43 66t-73 25h-89Zm-40-112q3 14 14 23t25 9h89q14 0 25-8.5t14-21" +
        ".5l31-121q-27-5-61-6.5t-62-1.5q-23 0-49.5.5T154 404l24 124Zm437 2q3 13 14 21.5t25 8.5h89q14 0 2" +
        "5-9t14-23l26-125q-20-1-46-1.5t-46-.5q-30 0-66.5 1.5T584 409l31 121Z"

    ImageVector.Builder("Eyeglasses", NrSize.iconAction, NrSize.iconAction, VIEWPORT, VIEWPORT)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(NrPigment.black))
        .build()
}
