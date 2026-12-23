package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.writeFate

/** What became of a message of [conversationId], for the screen that shows it. */
internal sealed interface SendOutcome {
    val conversationId: Long

    /** The server has the message; [message] is null when its answer could not be read. */
    data class Sent(override val conversationId: Long, val message: DirectMessageResponse?) : SendOutcome

    data class Refused(override val conversationId: Long, val error: ApiResult.Error) : SendOutcome {
        /** A request already holds its one message: nothing else leaves until the other member accepts it. */
        val awaitsAcceptance: Boolean get() = error.reason == "REQUEST_NOT_ACCEPTED"
    }

    /** The member declined the rules of the community: the messages [keys] wait for them to try again. */
    data class Declined(override val conversationId: Long, val keys: Set<String>, val error: ApiResult.Error) :
        SendOutcome
}

/** What the answer makes of a message sent among [unsent]; null for a failure for now, which settles nothing. */
internal fun ApiResult<DirectMessageResponse>.outcome(conversationId: Long, unsent: UnsentMessages): SendOutcome? {
    val fate = writeFate

    return when (this) {
        is ApiResult.Success -> SendOutcome.Sent(conversationId, data)
        is ApiResult.Error -> when {
            reason == "COMMUNITY_TERMS_REQUIRED" -> SendOutcome.Declined(conversationId, unsent.leavingKeys, this)
            fate == WriteFate.Delivered -> SendOutcome.Sent(conversationId, null)
            fate == WriteFate.Refused -> SendOutcome.Refused(conversationId, this)
            else -> null
        }
    }
}
