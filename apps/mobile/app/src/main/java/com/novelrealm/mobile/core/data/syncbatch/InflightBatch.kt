package com.novelrealm.mobile.core.data.syncbatch

import kotlinx.serialization.Serializable

/**
 * The batch being sent, kept in the profile's `meta` until its answer is applied: a lost answer sends it again as it
 * was, under the same id, which the server recognises and does not apply twice. [request] is the body as sent.
 */
@Serializable
data class InflightBatch(val batchId: String, val request: String, val sent: SentRows)

/**
 * The version of every row a batch named, read with its values: the answer clears the mark of a row only while it is
 * still at that version, and takes the server's value only for a row the member did not change in between.
 */
@Serializable
data class SentRows(
    val novels: List<SentNovel> = emptyList(),
    val chapters: List<SentChapter> = emptyList(),
    val memberships: List<SentMembership> = emptyList(),
    val categories: List<SentCategory> = emptyList(),
    val clears: List<SentClear> = emptyList(),
    val preferences: List<SentPreference> = emptyList(),
) {
    val isEmpty: Boolean
        get() = novels.isEmpty() && categories.isEmpty() && clears.isEmpty() && preferences.isEmpty()

    /**
     * These rows less those the server refused, which keep their mark and their value. A refused novel takes its
     * chapters and its memberships with it: the server applied none of them, and the collector leaves them out with
     * the novel until it changes.
     */
    fun without(refused: Set<Pair<String, String>>): SentRows {
        if (refused.isEmpty()) return this

        val refusedNovels = novels.filter { (RejectedEntity.NOVEL to it.key) in refused }
        val novelKeys = refusedNovels.map { it.key + "|" }
        val novelIds = refusedNovels.map { it.id }.toSet()

        return copy(
            novels = novels.filterNot { it in refusedNovels },
            chapters = chapters.filterNot { chapter ->
                (RejectedEntity.CHAPTER to chapter.key) in refused || novelKeys.any { chapter.key.startsWith(it) }
            },
            memberships = memberships.filterNot { it.novelId in novelIds },
            categories = categories.filterNot { (RejectedEntity.CATEGORY to it.uuid) in refused },
            clears = clears.filterNot { (RejectedEntity.HISTORY_CLEAR to it.scope) in refused },
            preferences = preferences.filterNot { (RejectedEntity.PREFERENCE to it.key) in refused },
        )
    }

    /** The version a refused row was sent at, under which the collector leaves it out until it changes. */
    fun versionOf(entity: String, key: String): Long? = when (entity) {
        RejectedEntity.NOVEL -> novels.firstOrNull { it.key == key }?.version
        RejectedEntity.CHAPTER -> chapters.firstOrNull { it.key == key }?.version
        RejectedEntity.CATEGORY -> categories.firstOrNull { it.uuid == key }?.version
        RejectedEntity.HISTORY_CLEAR -> clears.firstOrNull { it.scope == key }?.clearedAt
        else -> preferences.firstOrNull { it.key == key }?.version
    }
}

/** A novel at [version]; not [marked] when sent only as the home of its chapters, its own groups unchanged. */
@Serializable
data class SentNovel(val id: Long, val key: String, val version: Long, val marked: Boolean)

/**
 * A chapter and the parts of it the batch named: the chapter row at [version], its marks if [marked], its position at
 * [positionVersion], its reading at [historyVersion] with the [duration] read since the last push, and its [finishes]
 * the server did not hold. A part not marked is null.
 */
@Serializable
data class SentChapter(
    val id: Long,
    val key: String,
    val version: Long,
    val marked: Boolean,
    val positionVersion: Long?,
    val historyVersion: Long?,
    val duration: Long,
    val finishes: List<Long> = emptyList(),
)

@Serializable
data class SentMembership(val novelId: Long, val categoryId: Long, val uuid: String, val version: Long)

@Serializable
data class SentCategory(val id: Long, val uuid: String, val version: Long)

/** A clear is at its time: a newer clear of the same scope, made during the push, stays to send. */
@Serializable
data class SentClear(val scope: String, val clearedAt: Long)

@Serializable
data class SentPreference(val key: String, val version: Long)

/** The natural key of a novel on every device and the server: its family and its address. */
fun novelKey(family: String, url: String): String = "$family|$url"

/** The natural key of a chapter: its novel's, then its address in the novel. */
fun chapterKey(family: String, url: String, chapterUrl: String): String = "$family|$url|$chapterUrl"
