package com.novelrealm.mobile.core.data.profile

import com.novelrealm.client.api.MemberAlertsApi
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberAlertsRequest
import com.novelrealm.mobile.core.network.safeApiCall

class MemberAlertsRepository(private val api: MemberAlertsApi) {
    suspend fun update(memberId: Long, level: FollowAlerts) = safeApiCall {
        api.update(memberId, MemberAlertsRequest(level))
    }
}
