package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A gesture drawn by [show] before [send] reaches the server, and taken back by [undo] when it does not go through. */
class ImmediateGesture<T>(val show: () -> Unit, val undo: (ApiResult.Error) -> Unit,
    val send: suspend () -> ApiResult<T>)

/**
 * Gestures that answer under the finger, one at a time for each key: a second tap while the first is on its way is
 * ignored, for what it would put back is a guess the server never confirmed.
 */
class ImmediateGestures<K>(private val scope: CoroutineScope) {
    private val sending = mutableSetOf<K>()

    /** Shows [gesture], then hands the answer of the server to [confirmed], which replaces the guess. */
    fun <T> run(key: K, gesture: ImmediateGesture<T>, confirmed: (T) -> Unit = {}) {
        if (!sending.add(key)) return

        gesture.show()
        scope.launch {
            when (val result = gesture.send()) {
                is ApiResult.Success -> confirmed(result.data)
                is ApiResult.Error -> gesture.undo(result)
            }

            sending -= key
        }
    }
}
