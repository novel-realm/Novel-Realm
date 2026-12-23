package com.novelrealm.mobile.core.data.syncschedule

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

/**
 * The calls of the community whose answer the server veils by the member's reading progress, checks against it or
 * counts from it: the feed and its posts, the notifications, the passage one of them opens, the reviews, the comments,
 * posts and stats of a member. A chapter just finished then unveils what it should, the anchor of a post on it is
 * accepted, and the stats count it. The discussions of a chapter are not among them: inside the reader the server veils
 * nothing by progress, and a comment must not wait there.
 */
private val GATED = listOf(
    Regex("^/api/passages/annotations/[^/]+/anchor$"),
    Regex("^/api/social/(feed|posts|composer)(/.*)?$"),
    Regex("^/api/notifications(/[0-9]+)?$"),
    Regex("^/api/novels/[^/]+/reviews(/.*)?$"),
    Regex("^/api/members/[^/]+/(comments|posts|stats)(/.*)?$"),
)

/**
 * What is veiled as it is read alone: the lines of the bell, whose count and receipts wait for nothing, and the
 * messages of a conversation for their shared cards, while sending one waits for nothing either.
 */
private val GATED_READS = listOf(
    Regex("^/api/social/notifications(/(?!unread-count$)[^/]+)?$"),
    Regex("^/api/messaging/conversations/[^/]+/messages(/[^/]+(/anchor)?)?$"),
)

/** Whether the answer of a [method] call to [path] depends on the member's reading progress. */
fun isSpoilerGated(method: String, path: String): Boolean =
    GATED.any { it.matches(path) } || method == "GET" && GATED_READS.any { it.matches(path) }

/**
 * Before a call whose answer depends on the reading progress, the changes waiting reach it first, within the budget of
 * [SYNC_FLUSH_BUDGET]: [flush] returns at the latest then, and the call goes on whatever became of it. OkHttp runs the
 * interceptors on its own threads, never on the main one, which this one waits on.
 */
class SpoilerFlush(private val flush: suspend () -> Unit) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        if (isSpoilerGated(request.method, request.url.encodedPath)) runBlocking { flush() }

        return chain.proceed(request)
    }
}
