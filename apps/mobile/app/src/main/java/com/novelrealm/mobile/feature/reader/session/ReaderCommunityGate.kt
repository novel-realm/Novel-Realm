package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chaptertext.CommunityLink
import com.novelrealm.mobile.core.data.chaptertext.ReaderRepository
import com.novelrealm.mobile.core.data.communitypick.COMMUNITY_LINK_BUDGET
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.feature.reader.page.Community
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

/** The community of the chapter read: where it stands, and the server's ids it goes by once it is ready. */
data class ChapterCommunity(val community: Community, val link: CommunityLink = CommunityLink())

/**
 * The community of a chapter waits for the server's id of the chapter, which the link lane writes in `chapter_link`:
 * its marks, reactions, comments and quotes show then, and their skeleton meanwhile. Opening a chapter of a novel the
 * server does not know yet asks the link lane for it before any other novel, once per novel. A report that fails, that
 * the server refuses or that takes longer than a community action waits ends the skeleton, until the member asks again
 * or the ids arrive. Signed out, or once the server left the chapter out of its novel, the community stays off.
 */
class ReaderCommunityGate(private val repository: ReaderRepository, private val signedIn: StateFlow<Boolean>) {

    private val requested = mutableSetOf<Long>()
    private val retries = MutableStateFlow(0)

    fun observe(chapterId: Long, novelId: Long): Flow<ChapterCommunity> =
        combine(repository.subscribeLink(chapterId, novelId), signedIn, overdue()) { link, signed, overdue ->
            val asked = novelId in requested

            when {
                !signed -> ChapterCommunity(Community.OFF)
                link.serverChapterId != null && link.serverNovelId != null -> ChapterCommunity(Community.READY, link)
                link.settled && asked -> ChapterCommunity(Community.OFF)
                link.standing == LinkStanding.REFUSED -> ChapterCommunity(Community.REFUSED)
                link.standing == LinkStanding.PERSONAL -> ChapterCommunity(Community.PERSONAL)
                overdue || (link.standing == LinkStanding.DELAYED && asked) -> ChapterCommunity(link.delayed())
                else -> ChapterCommunity(Community.CONNECTING)
            }
        }.distinctUntilChanged().onEach {
            if (it.community == Community.CONNECTING && requested.add(novelId)) repository.requestLink(novelId)
        }

    private fun CommunityLink.delayed() =
        if (serverNovelId == null) Community.DELAYED else Community.CHAPTER_DELAYED

    /** Asks again for the community of the novel of [chapter], which the member waits for from now. */
    suspend fun retry(chapter: ReaderChapter?) {
        val novelId = chapter?.novel?.id ?: return

        requested += novelId
        repository.requestLink(novelId)
        retries.update { it + 1 }
    }

    /** Whether the member has waited as long as a community action does, since the opening or their last retry. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun overdue(): Flow<Boolean> = retries.transformLatest {
        emit(false)
        delay(COMMUNITY_LINK_BUDGET)
        emit(true)
    }
}
