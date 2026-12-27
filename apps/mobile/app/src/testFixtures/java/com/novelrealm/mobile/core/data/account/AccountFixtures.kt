package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.model.AuthProviderType
import com.novelrealm.client.model.LoginResponse
import com.novelrealm.client.model.UserResponse

private const val CREATED_AT = "2026-01-01T00:00:00Z"

/** The repository over fakes, each replaced by the one a test sets up. */
fun userRepository(
    profileApi: ProfileApi = FakeProfileApi(),
    mentionApis: FakeMentionApis = FakeMentionApis(),
): UserRepository = UserRepository(profileApi, mentionApis, mentionApis)

/** A user signed in with an email, with neither bio nor images, which a test completes with `copy`. */
fun user(id: Long, pseudo: String, email: String? = null): UserResponse = UserResponse(
    admin = false,
    avatarUrl = null,
    bannerUrl = null,
    bio = null,
    createdAt = CREATED_AT,
    email = email,
    id = id,
    language = null,
    provider = AuthProviderType.LOCAL,
    pseudo = pseudo,
)

/** The answer of a login: the fields of [user] and the token of the session. */
fun loginResponse(user: UserResponse, token: String): LoginResponse = LoginResponse(
    admin = user.admin,
    avatarUrl = user.avatarUrl,
    bannerUrl = user.bannerUrl,
    bio = user.bio,
    createdAt = user.createdAt,
    email = user.email,
    id = user.id,
    language = user.language,
    provider = user.provider,
    pseudo = user.pseudo,
    token = token,
)
