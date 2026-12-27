package com.novelrealm.mobile.core.ui.attachment.quote

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.CardRatio
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

sealed interface QuotePrint {
    data object Printing : QuotePrint
    data object Failed : QuotePrint
    data class Printed(val image: ImageBitmap) : QuotePrint
}

internal const val QUOTE_THUMBNAIL_WIDTH = 360

@Composable
internal fun rememberQuotePrint(width: Int, print: suspend (Int) -> Bitmap?): QuotePrint {
    val printer by rememberUpdatedState(print)
    val result by key(width) {
        produceState<QuotePrint>(QuotePrint.Printing) {
            value = printer(width)?.let { QuotePrint.Printed(it.asImageBitmap()) } ?: QuotePrint.Failed
        }
    }

    return result
}

@Composable
internal fun QuoteImage(print: QuotePrint, description: String?, modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop) {
    when (print) {
        QuotePrint.Printing -> NrSkeletonBlock(modifier)
        QuotePrint.Failed -> Box(modifier.background(materialAppearance().colors.surfaceSubtle), Alignment.Center) {
            NrIcon(NrIconSpec(Icons.Outlined.BrokenImage, stringResource(R.string.ui_card_unavailable_description)),
                Modifier.size(NrSize.iconAction))
        }
        is QuotePrint.Printed -> Image(print.image, description, modifier, contentScale = scale)
    }
}

/** The ratio of a card's design, 4:5 when the post has none. */
internal fun cardRatio(ratio: CardRatio?): Float = when (ratio) {
    CardRatio.STORY -> STORY_RATIO
    CardRatio.SQUARE -> 1f
    else -> NrSocialGeometry.QUOTE_RATIO
}

private const val STORY_RATIO = 9f / 16f
