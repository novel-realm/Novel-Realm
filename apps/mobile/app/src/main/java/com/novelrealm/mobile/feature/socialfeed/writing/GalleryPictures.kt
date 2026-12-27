package com.novelrealm.mobile.feature.socialfeed.composertools

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia

/** The gallery, which lets the member choose no more pictures than the post still takes. */
internal object GalleryPictures : ActivityResultContract<Int, List<Uri>>() {
    /** The contract for several pictures refuses a limit of one. */
    override fun createIntent(context: Context, input: Int): Intent {
        val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

        return if (input > 1) PickMultipleVisualMedia(input).createIntent(context, images)
            else PickVisualMedia().createIntent(context, images)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> =
        PickMultipleVisualMedia().parseResult(resultCode, intent)
}
