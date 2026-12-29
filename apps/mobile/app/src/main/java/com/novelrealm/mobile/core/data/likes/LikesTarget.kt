package com.novelrealm.mobile.core.data.likes

import kotlinx.serialization.Serializable

@Serializable
sealed interface LikesTarget {
    val id: Long

    @Serializable
    data class Post(override val id: Long) : LikesTarget

    @Serializable
    data class Reply(override val id: Long) : LikesTarget
}
