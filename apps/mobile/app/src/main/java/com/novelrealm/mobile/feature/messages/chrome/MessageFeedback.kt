package com.novelrealm.mobile.feature.messages.chrome

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND

private const val TOO_MANY_REQUESTS = 429

internal fun ApiResult.Error.wording(): UiText = catalogueText() ?: when (code) {
    HTTP_FORBIDDEN, HTTP_NOT_FOUND -> UiText.Resource(R.string.messages_feedback_conversation_unavailable)
    TOO_MANY_REQUESTS -> UiText.Resource(R.string.messages_feedback_too_many_requests)
    else -> toUiText()
}

@Composable
internal fun messageFeedback(loading: Boolean, error: UiText?, hasContent: Boolean,
    retry: () -> Unit): NrScreenFeedback {
    val offline = error == UiText.Resource(R.string.error_network_unreachable_message) && messageOffline()
    val errorText = if (error == null) null else if (offline) {
        UiText.Resource(R.string.messages_feedback_offline_label).resolve()
    } else error.resolve()

    val retryLabel = UiText.Resource(R.string.common_retry).resolve()
    val failure = if (errorText == null) null else NrMessage(errorText, "", NrMessageActionSpec(retryLabel, retry))
    val phase = when {
        loading && !hasContent -> NrPhase.Loading(NrSkeletonPattern.Row)
        failure != null && offline && !hasContent -> NrPhase.Offline(failure, false)
        failure != null && !hasContent -> NrPhase.Error(failure)
        else -> NrPhase.Content
    }

    return NrScreenFeedback(phase, banner = failure?.takeIf { hasContent && !offline })
}

@Composable
internal fun messageOffline(): Boolean =
    !networkAvailable()

/**
 * The feedback of a screen whose list alone gives way to what it waits for or what failed: the search and the filters
 * above the list stay, since they are the way out of it.
 */
internal fun NrScreenFeedback.aroundList(): NrScreenFeedback = copy(phase = NrPhase.Content)
