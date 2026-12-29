package com.novelrealm.mobile.core.data.cardprint.thumbnail

import android.content.Intent
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import java.io.IOException

internal fun CardSource.printRequest(signature: String?, width: Int, format: CardRatio? = null) =
    ThumbnailRequest(passage, width, signature, quoteId, format?.key, design, photoUrl)

/** All pages in the author's format and the same caption as La Forge's system share. */
internal suspend fun CardMediaRepository.shareQuote(printer: QuoteThumbnails, source: CardSource,
    signature: String?): Intent? = try {
    printer.shipment(source.printRequest(signature, 0))?.let { share(it) }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}
