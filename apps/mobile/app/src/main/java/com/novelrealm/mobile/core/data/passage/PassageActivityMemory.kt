package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.model.ChapterActivityResponse
import com.novelrealm.mobile.core.data.catalog.RecentEntries
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult

/** As many chapters as the reader keeps: the current one, and the ones just left. */
private const val REMEMBERED_ACTIVITIES = 3

/**
 * The activity of the last chapters, kept in memory so that the marks of a chapter opened again are drawn at once.
 * [call] sends the request. The activity carries the reactions of the member signed in, so the memory forgets it when
 * the session ends.
 */
class PassageActivityMemory internal constructor(
    private val call: suspend (Long) -> ApiResult<ChapterActivityResponse>,
) : SessionScoped {

    private val activities = RecentEntries<Long, ChapterActivityResponse>(REMEMBERED_ACTIVITIES)

    /** Changes with each session, so that the answer of a request the previous member sent is not kept. */
    @Volatile private var session = 0

    /** Always a new request, whose answer [cached] then gives. */
    suspend fun fetch(chapterId: Long): ApiResult<ChapterActivityResponse> {
        val started = session
        val result = call(chapterId)

        if (result is ApiResult.Success) synchronized(activities) {
            if (started == session) activities.put(chapterId, result.data)
        }

        return result
    }

    /** The activity of a chapter as last fetched or changed in this session, or null. */
    fun cached(chapterId: Long): ChapterActivityResponse? = activities[chapterId]

    /** Replaces the activity the memory holds with what the reader changed, for the next opening of the chapter. */
    fun keep(chapterId: Long, activity: ChapterActivityResponse) {
        if (activities[chapterId] != null) activities.put(chapterId, activity)
    }

    override fun onSessionEnded() {
        synchronized(activities) {
            session++
            activities.clear()
        }
    }
}
