// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.novelrealm.mobile.core.designsystem.colorscheme.system.themeColorScheme
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.systemMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape

@Composable
fun NovelRealmTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    motion: NrMotion = systemMotion(),
    content: @Composable NrAppearance.() -> Unit,
) {
    NovelRealmTheme(NrAppearance(darkTheme, motion), content)
}

@Composable
fun NovelRealmTheme(appearance: NrAppearance, content: @Composable NrAppearance.() -> Unit) {
    val scheme = themeColorScheme(appearance)
    val resolved = remember(appearance, scheme) { appearance.resolved(scheme) }

    CompositionLocalProvider(LocalNrAppearance provides appearance) {
        MaterialExpressiveTheme(colorScheme = scheme, motionScheme = appearance.motion.scheme,
            shapes = NrShape.material, typography = Typography) {
            resolved.content()
        }
    }
}

@Composable
fun NovelRealmWordmark(
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
) {
    val colors = MaterialTheme.colorScheme

    Text(
        modifier = modifier,
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.onSurface)) { append("Novel") }
            withStyle(SpanStyle(color = colors.primary)) { append("Realm") }
        },
        style = style.copy(fontWeight = FontWeight.Bold),
    )
}
