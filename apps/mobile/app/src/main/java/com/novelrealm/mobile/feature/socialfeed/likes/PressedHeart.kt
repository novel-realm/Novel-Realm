package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.likes.LikesTarget
import kotlinx.serialization.Serializable

/** The heart whose list opens. [revealed] says that the reader lifted the mark of the post. */
@Serializable
internal data class PressedHeart(val target: LikesTarget, val count: Long, val revealed: Boolean) {
    fun savedIn(handle: SavedStateHandle) = handle.apply {
        set(ID, target.id)
        set(REPLY, target is LikesTarget.Reply)
        set(COUNT, count)
        set(REVEALED, revealed)
    }

    companion object {
        private const val ID = "targetId"
        private const val REPLY = "reply"
        private const val COUNT = "count"
        private const val REVEALED = "revealed"

        fun from(handle: SavedStateHandle): PressedHeart {
            val id: Long = checkNotNull(handle[ID])
            val target = if (handle[REPLY] ?: false) LikesTarget.Reply(id) else LikesTarget.Post(id)

            return PressedHeart(target, handle[COUNT] ?: 0L, handle[REVEALED] ?: false)
        }
    }
}
