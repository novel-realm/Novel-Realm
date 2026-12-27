package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The raw values of the kit: spacing, radii, sizes, motion, opacity and colours, which the Nr* tokens name. */
object NrSharedTokens {
    object Space {
        val none = 0.dp
        val hair = 2.dp
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val xl = 20.dp
        val xxl = 24.dp
        val section = 32.dp
        val hero = 48.dp
    }

    object Radius {
        val none = 0.dp
        val tiny = 4.dp
        val small = 8.dp
        val medium = 12.dp
    }

    object Size {
        val touch = 48.dp
        val field = 56.dp
        val bar = 64.dp
        val expandedBar = 96.dp
        val row = 56.dp
        val twoLineRow = 72.dp
        val gridMin = 120.dp
        val iconMeta = 16.dp
        val iconCompact = 18.dp
        val iconInline = 20.dp
        val iconAction = 24.dp
        val iconState = 32.dp
    }

    object Duration {
        const val fast = 100
        const val normal = 180
        const val enter = 240
        const val exit = 160
        const val fadeThrough = 200
        const val pulse = 900
    }

    object Curve {
        val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val decelerate = CubicBezierEasing(0f, 0f, 0.2f, 1f)
        val accelerate = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    }

    object Opacity {
        const val hover = 0.08f
        const val pressed = 0.12f
        const val disabledInk = 0.38f
        const val overlay = 0.56f
        const val scrim = 0.45f
    }

    object Light {
        val ink = Color(0xFF0A0A0C)
        val successInk = Color(0xFF166534)
        val successSurface = Color(0xFFDCFCE7)
        val warningInk = Color(0xFF854D0E)
        val warningSurface = Color(0xFFFEF3C7)
        val onMedia = Color(0xFFFFFFFF)
    }

    object Dark {
        val liked = Color(0xFFFF5C72)
        val successInk = Color(0xFF86EFAC)
        val successSurface = Color(0xFF143223)
        val warningInk = Color(0xFFFCD34D)
        val warningSurface = Color(0xFF332913)
        val onMedia = Color(0xFFFFFFFF)
    }

    object Accents {
        val crimson = AccentPalette(Color(0xFFF43F5E), Color(0xFFFB7185), Color(0xFFBE123C))
        val ember = AccentPalette(Color(0xFFF97316), Color(0xFFFB923C), Color(0xFF9A3412))
        val amber = AccentPalette(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFF92400E))
        val emerald = AccentPalette(Color(0xFF10B981), Color(0xFF34D399), Color(0xFF065F46))
        val azure = AccentPalette(Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF1D4ED8))
        val violet = AccentPalette(Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFF6D28D9))
    }
}
