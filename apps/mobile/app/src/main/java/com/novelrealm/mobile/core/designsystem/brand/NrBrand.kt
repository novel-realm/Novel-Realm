package com.novelrealm.mobile.core.designsystem.brand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private val WORDMARK_TRACKING = (-0.03).em
private val TAGLINE_TRACKING = 0.22.em

val NrQuillSize: Dp = 64.dp

private val LOCKUP_QUILL = 48.dp

/** The quill of the logo, in the accent of the theme: the launcher icon draws it in its own blue. */
@Composable
fun NrQuill(modifier: Modifier = Modifier, size: Dp = NrQuillSize) {
    Icon(painterResource(R.drawable.ic_quill), contentDescription = null, modifier.size(size),
        tint = MaterialTheme.colorScheme.primary)
}

@Composable
fun NrBrandLockup(tagline: String, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme

    Column(modifier.semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrQuill(size = LOCKUP_QUILL)
        Text(stringResource(R.string.app_name), color = colors.onBackground, textAlign = TextAlign.Center,
            style = type.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = WORDMARK_TRACKING))
        Text(tagline.uppercase(LocalConfiguration.current.locales[0]), color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = type.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = TAGLINE_TRACKING))
    }
}
