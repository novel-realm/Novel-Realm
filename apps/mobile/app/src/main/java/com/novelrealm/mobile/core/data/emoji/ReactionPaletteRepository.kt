package com.novelrealm.mobile.core.data.emoji

import com.novelrealm.client.api.ReactionFrequencyApi
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.ui.emoji.palette.DefaultReactions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart

private const val FREQUENT_LIMIT = 36
private const val SYNC_INTERVAL_MILLIS = 24L * 60 * 60 * 1000

/**
 * What a reaction picker shows: the catalog by group once loaded, and the reader's emoji, most used first, filled up
 * with the defaults. [tones] maps a base emoji to the skin tone variant the reader chose for it.
 */
data class ReactionPaletteSnapshot(
    val groups: Map<EmojiGroup, List<EmojiEntry>> = emptyMap(),
    val frequent: List<EmojiEntry> = emptyList(),
    val tones: Map<String, String> = emptyMap(),
)

/**
 * The emoji of the reactions: the catalog, the reader's ranking and skin tones on the device, and the ranking the
 * server derives from the reactions it stores, merged once a day so that a new phone starts with the reader's
 * favourites. A use is recorded by its base emoji, so that 👍 and 👍🏽 rank as one.
 */
class ReactionPaletteRepository(
    private val api: ReactionFrequencyApi,
    private val catalogStore: EmojiCatalogStore,
    private val frequencyStore: ReactionFrequencyStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    val palette: Flow<ReactionPaletteSnapshot> =
        combine(catalogFlow(), frequencyStore.frequency) { catalog, frequency -> snapshot(catalog, frequency) }

    suspend fun search(query: String): EmojiSearchResult {
        val catalog = catalogStore.catalog()

        return EmojiSearch(catalog).search(query, ranked(catalog, frequencyStore.frequency.value))
    }

    suspend fun record(emoji: String) {
        val base = catalogStore.catalog().entryOf(emoji)?.emoji ?: emoji

        frequencyStore.update { it.copy(entries = FrecencyScore.record(it.entries, base, clock())) }
    }

    fun chooseTone(base: String, variant: String) {
        frequencyStore.update { frequency ->
            val tones = if (variant == base) frequency.tones - base else frequency.tones + (base to variant)

            frequency.copy(tones = tones)
        }
    }

    /** Merges the server's ranking when the last merge is a day old; a failure leaves it for the next time. */
    suspend fun sync(): ApiResult<Unit> {
        val now = clock()

        if (now - frequencyStore.frequency.value.syncedAt < SYNC_INTERVAL_MILLIS) return ApiResult.Success(Unit)

        return when (val result = safeApiCall { api.frequent(FREQUENT_LIMIT) }) {
            is ApiResult.Error -> result
            is ApiResult.Success -> {
                val remote = result.data.associate { it.emoji to it.score }

                frequencyStore.update { frequency ->
                    frequency.copy(entries = FrecencyScore.merge(frequency.entries, remote, now), syncedAt = now)
                }

                ApiResult.Success(Unit)
            }
        }
    }

    private fun catalogFlow(): Flow<EmojiCatalog?> =
        flow<EmojiCatalog?> { emit(catalogStore.catalog()) }.onStart { emit(null) }

    private fun snapshot(catalog: EmojiCatalog?, frequency: ReactionFrequency): ReactionPaletteSnapshot {
        if (catalog == null) return ReactionPaletteSnapshot(tones = frequency.tones)

        val frequent = ranked(catalog, frequency).mapNotNull(catalog::entryOf)

        return ReactionPaletteSnapshot(catalog.groups, frequent, frequency.tones)
    }

    private fun ranked(catalog: EmojiCatalog, frequency: ReactionFrequency): List<String> =
        (FrecencyScore.rank(frequency.entries, clock()) + DefaultReactions)
            .mapNotNull { catalog.entryOf(it)?.emoji }
            .distinct()
            .take(FREQUENT_LIMIT)

}
