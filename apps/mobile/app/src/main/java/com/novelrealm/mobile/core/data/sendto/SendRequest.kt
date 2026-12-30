package com.novelrealm.mobile.core.data.sendto

import com.novelrealm.mobile.core.ui.sendto.Recipient
import kotlinx.serialization.Serializable

@Serializable
internal data class SendRequest(val item: SendItem, val start: SendStart = SendStart.Grid)

internal data class SendToForm(val request: SendRequest, val covered: Boolean)

@Serializable
internal sealed interface SendStart {
    @Serializable
    data object Grid : SendStart

    /** The friends, the Fil and the other apps for a quote, which has a [postId] once it is published. */
    @Serializable
    data class Destinations(val postId: Long? = null) : SendStart

    @Serializable
    data object Search : SendStart

    @Serializable
    data class Pick(val person: Recipient) : SendStart
}
