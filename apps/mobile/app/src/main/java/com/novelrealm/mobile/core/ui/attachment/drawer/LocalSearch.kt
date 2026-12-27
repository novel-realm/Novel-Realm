package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One snapshot per opening. Only the latest search may replace the rows on screen. */
@Stable
internal class LocalSearch<Index : Any, Rows : Any>(
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher,
    private val load: suspend () -> Index?,
    private val search: (Index, String) -> Rows,
) {
    var query by mutableStateOf("")
        private set
    var rows by mutableStateOf<Rows?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    private var index: Index? = null
    private var results: Job? = null

    init {
        retry()
    }

    fun retry() {
        failed = false
        results?.cancel()
        results = scope.launch {
            index = try {
                withContext(worker) { load() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }

            failed = index == null
            index?.let { rows = matches(it, query) }
        }
    }

    fun update(value: String) {
        query = value

        val current = index ?: return

        results?.cancel()
        results = scope.launch { rows = matches(current, value) }
    }

    private suspend fun matches(index: Index, value: String): Rows = withContext(worker) { search(index, value) }
}
