package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A gesture drawn by [show] before [send] reaches the server, and taken back by [undo] when it does not go through.
 * [send] sets a state, so that sending it twice is the same as once.
 */
class ImmediateGesture<T>(val show: () -> Unit, val undo: (ApiResult.Error) -> Unit,
    val send: suspend () -> ApiResult<T>)

/**
 * Gestures that answer under the finger, one at a time for each key: a second tap while the first is on its way is
 * ignored, for what it would put back is a guess the server never confirmed.
 */
class ImmediateGestures<K>(private val scope: CoroutineScope) {
    private val sending = mutableSetOf<K>()

    /**
     * Shows [gesture], sent even if its screen closes, then hands the answer of the server to [confirmed], which
     * replaces the guess.
     */
    fun <T> run(key: K, gesture: ImmediateGesture<T>, confirmed: (T) -> Unit = {}) {
        if (!sending.add(key)) return

        gesture.show()
        scope.launch {
            when (val result = withContext(NonCancellable) { answerOf(gesture) }) {
                is ApiResult.Success -> confirmed(result.data)
                is ApiResult.Error -> gesture.undo(result)
            }

            sending -= key
        }
    }

    // A lost answer does not say whether the server did the work: undone at once, the page could show the opposite.
    private suspend fun <T> answerOf(gesture: ImmediateGesture<T>): ApiResult<T> {
        val first = gesture.send()

        return if (first is ApiResult.Error && first.isConnectionFailure) gesture.send() else first
    }
}
