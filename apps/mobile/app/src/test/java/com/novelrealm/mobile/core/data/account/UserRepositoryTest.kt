package com.novelrealm.mobile.core.data.account

import com.novelrealm.mobile.core.data.preferences.OwnAvatar
import com.novelrealm.mobile.core.data.preferences.OwnAvatarStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MultipartBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val IMAGE_SIZE = 64
private val USER = user(id = 1, pseudo = "Lia", email = "lia@example.org")

class UserRepositoryTest {

    private var lastUpload: Pair<ImageKind, MultipartBody.Part>? = null
    private var lastDeletion: ImageKind? = null

    private val profileApi = FakeProfileApi().apply {
        onUploadImage = { image, file ->
            lastUpload = image to file
            USER
        }

        onDeleteImage = { image ->
            lastDeletion = image
            USER
        }
    }

    private val repository = userRepository(profileApi = profileApi)

    @Test
    fun imageIsSentAsTheFilePartOfItsRoute() = runTest {
        val result = repository.uploadImage(ImageKind.BANNER, ByteArray(IMAGE_SIZE), mimeType = null)

        assertEquals(ApiResult.Success(USER), result)

        val (route, part) = requireNotNull(lastUpload)
        assertEquals(ImageKind.BANNER, route)
        assertEquals("""form-data; name="file"; filename="upload"""", part.headers?.get("Content-Disposition"))
        assertEquals("image/*", part.body.contentType().toString())
        assertEquals(IMAGE_SIZE.toLong(), Buffer().also { part.body.writeTo(it) }.size)
    }

    @Test
    fun imageIsDeletedOnItsRoute() = runTest {
        repository.deleteImage(ImageKind.AVATAR)

        assertEquals(ImageKind.AVATAR, lastDeletion)
    }

    @Test
    fun everyAnswerOfTheOwnAccountKeepsItsAvatarForTheTabs() = runTest {
        val avatars = OwnAvatarStore(InMemorySharedPreferences())
        val mentions = FakeMentionApis()
        val withAvatars = UserRepository(profileApi, mentions, mentions, ownAvatar = avatars)
        profileApi.onMe = { USER.copy(avatarUrl = "/avatars/1.webp") }
        profileApi.onUpdateMe = { USER.copy(pseudo = "Liane", avatarUrl = "/avatars/1.webp") }

        withAvatars.getMe()
        assertEquals(OwnAvatar(1, "Lia", "/avatars/1.webp"), avatars.avatar.value)

        withAvatars.updateProfile("Liane", bio = null)
        assertEquals(OwnAvatar(1, "Liane", "/avatars/1.webp"), avatars.avatar.value)

        withAvatars.deleteImage(ImageKind.AVATAR)
        assertEquals(OwnAvatar(1, "Lia", null), avatars.avatar.value)
    }

    @Test
    fun readsOfTheAccountAskedTogetherShareOneRequest() = runTest {
        val answer = CompletableDeferred<Unit>()
        var requests = 0
        profileApi.onMe = {
            requests++
            answer.await()
            USER
        }

        val language = async { repository.getMe() }
        val libraryUpdate = async { repository.getMe() }

        runCurrent()
        answer.complete(Unit)

        val answers = listOf(language, libraryUpdate).map { it.await() }

        assertEquals(listOf(ApiResult.Success(USER), ApiResult.Success(USER)), answers)
        assertEquals(1, requests)

        repository.getMe()

        assertEquals(2, requests)
    }

    @Test
    fun anAccountOpeningWhileThePreviousSelfReadIsInFlightGetsItsOwnEmailAndAvatar() = runTest {
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val avatars = OwnAvatarStore(InMemorySharedPreferences())
        val mentions = FakeMentionApis()
        val users = UserRepository(profileApi, mentions, mentions, ownAvatar = avatars).also(session::register)
        val answer = CompletableDeferred<Unit>()
        val next = user(2, "Mira", "mira@example.org")
        profileApi.onMe = {
            if (session.userId() == USER.id) USER.also { answer.await() } else next
        }

        session.onAuthenticated("first", USER.pseudo, USER.id)

        val first = async { users.getMe() }
        runCurrent()
        session.onLoggedOut()
        session.onAuthenticated("second", next.pseudo, next.id)

        val second = async { users.getMe() }
        runCurrent()
        answer.complete(Unit)

        assertEquals(next.email, second.await().dataOrNull()?.email)
        assertNull(first.await().dataOrNull())
        assertEquals(next.id, avatars.avatar.value.accountId)
    }

    @Test
    fun aReadLeftByItsCallerIsAskedAgainByTheOneThatWaitedForIt() = runTest {
        val answer = CompletableDeferred<Unit>()
        var requests = 0
        profileApi.onMe = {
            requests++
            answer.await()
            USER
        }

        val left = async { repository.getMe() }

        runCurrent()

        val waiting = async { repository.getMe() }

        runCurrent()
        left.cancel()
        runCurrent()
        answer.complete(Unit)

        assertEquals(ApiResult.Success(USER), waiting.await())
        assertEquals(2, requests)
    }
}
