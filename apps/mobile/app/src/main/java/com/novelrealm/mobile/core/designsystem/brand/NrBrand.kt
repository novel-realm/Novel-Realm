package com.novelrealm.mobile.core.designsystem.brand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private val WORDMARK_TRACKING = (-0.03).em
private val TAGLINE_TRACKING = 0.22.em

private val LOCKUP_QUILL = 96.dp

@Composable
fun NrQuill(size: Dp, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary,
    description: String? = null) {
    NrIcon(NrIconSpec(ImageVector.vectorResource(R.drawable.ic_quill), description, size), modifier, tint)
}

@Composable
fun NrBrandLockup(tagline: String, modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme

    Column(modifier.semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrQuill(LOCKUP_QUILL)
        Text(stringResource(R.string.app_name), color = colors.onBackground, textAlign = TextAlign.Center,
            style = type.displaySmall.wordmark())
        Text(tagline.uppercase(LocalConfiguration.current.locales[0]), color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = type.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = TAGLINE_TRACKING))
    }
}

/** The title of a page reached from the brand, in the letters of its name. */
@Composable
fun NrBrandTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.headlineLarge.wordmark())
}

private fun TextStyle.wordmark(): TextStyle = copy(fontWeight = FontWeight.Black, letterSpacing = WORDMARK_TRACKING)
