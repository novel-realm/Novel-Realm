package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The list can grow while the member types. A new search cancels only the previous search, never the load. */
@Stable
internal class LocalSearch<Index : Any, Rows : Any>(
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher,
    private val load: Flow<Index>,
    private val search: (Index, String) -> Rows,
) {
    var query by mutableStateOf("")
        private set
    var rows by mutableStateOf<Rows?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    private var index: Index? = null
    private var loading: Job? = null
    private var results: Job? = null

    init {
        retry()
    }

    fun retry() {
        failed = false
        loading?.cancel()
        loading = scope.launch {
            load.flowOn(worker)
                .onEmpty { failed = true }
                .catch { error ->
                    if (error !is Exception) throw error

                    failed = index == null
                }
                .collect {
                    index = it
                    update(query)
                }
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
