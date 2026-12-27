package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.mobile.core.network.safeApiCall

class SocialFeedRepository(private val socialFeed: SocialFeedApi) {
    suspend fun page(cursor: String?) = safeApiCall {
        socialFeed.feed(SocialFeedApi.ScopeFeed.COMMUNITY, cursor)
    }
}
