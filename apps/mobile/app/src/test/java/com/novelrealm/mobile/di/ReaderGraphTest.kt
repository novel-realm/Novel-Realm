package com.novelrealm.mobile.di

import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReaderGraphTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun chapterAndPassagePanelsShareTheProfileUntilTheirReaderIsCleared() = runTest {
        var reads = 0L
        val users = userRepository(FakeProfileApi().apply { onMe = { user(++reads, "Reader") } })
        val discussions = DiscussionStores(users, GifRepository(FakeGifApi()), backgroundScope, signedInGifFavorites())
        val reader = ReaderEntry(discussions)
        val other = ReaderEntry(discussions)

        assertEquals(1L, reader.panel("chapter").composer.currentUser().dataOrNull()?.id)
        assertEquals(1L, reader.panel("passage").composer.currentUser().dataOrNull()?.id)
        assertEquals(2L, other.panel("chapter").composer.currentUser().dataOrNull()?.id)
        reader.viewModelStore.clear()

        assertEquals(3L, reader.panel("chapter").composer.currentUser().dataOrNull()?.id)
        assertEquals(2L, other.panel("passage").composer.currentUser().dataOrNull()?.id)
        assertEquals(3L, reads)
    }

    private class Panel(val composer: DiscussionComposerStore) : ViewModel()

    private class ReaderEntry(discussions: DiscussionStores) : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
        private val extras = MutableCreationExtras().apply { set(VIEW_MODEL_STORE_OWNER_KEY, this@ReaderEntry) }
        private val factory = viewModelFactory { initializer { discussions.create(this, ::Panel) } }

        fun panel(key: String) = ViewModelProvider.create(this, factory, extras)[key, Panel::class]
    }
}
