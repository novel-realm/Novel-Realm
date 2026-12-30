package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.api.QuotePrintApi
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.prints.image.toCardPrint
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.network.safeApiCall
import java.io.File
import java.io.IOException
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody

internal class PrintServer(
    private val disk: CardDisk,
    private val api: QuotePrintApi,
    private val photoFile: suspend (String) -> File?,
) : PrintUpload {
    override suspend fun send(quoteId: Long, print: CardPrint, current: Boolean) = withContext(disk.io) {
        safeApiCall {
            val recipe = requireNotNull(print.recipe)
            val image = disk.files.image(requireNotNull(print.local))
            val photo = if (recipe.picture.source == PictureSource.PHOTO) {
                print.photo?.let { photoFile(it) } ?: throw IOException("Missing card photo")
            } else null

            if (!disk.active || !image.isFile) throw IOException("Missing print")

            val key = print.local.takeIf { current }

            api.create(quoteId, current, image.part("image"), recipe.cardFields(), key, photo?.part("photo"))
                .toCardPrint()
        }
    }

    private fun File.part(field: String) =
        MultipartBody.Part.createFormData(field, "$field.jpg", asRequestBody("image/jpeg".toMediaType()))
}
