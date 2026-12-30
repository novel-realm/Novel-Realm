package com.novelrealm.mobile.core.data.card.store.session

import android.content.Context
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.work.CardWorker
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.sweep
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.startup.AppFolders
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import retrofit2.Retrofit

internal class CardDevice(
    val context: Context,
    val folders: AppFolders,
    val media: CardMediaRepository,
    val io: CoroutineDispatcher,
    val scope: CoroutineScope,
) {
    fun files(id: Long) = CardFiles.of(folders.noBackup, folders.cache, id)

    fun name(index: Int) = media.resources.getString(R.string.card_style_default_name, index)
}

internal class CardLibrary(
    private val device: CardDevice,
    private val session: SessionStore,
    private val server: (() -> Boolean) -> Retrofit,
) : SessionScoped {
    private var opened: CardSession? = null

    val pending = session.account.flatMapLatest { account ->
        if (account == null) flowOf(null) else current.problems.pending
    }

    val current: CardSession
        @Synchronized get() {
            val account = session.account.value
            val owner = account?.name?.toLongOrNull() ?: 0L

            opened?.takeIf { it.disk.owner == owner && it.disk.active }?.let { return it }
            opened?.disk?.close()

            val disk = CardDisk(device.files(owner), owner, device.io, device::name) {
                owner > 0 && account === session.account.value
            }

            return CardSession(device, disk, server { disk.active }) { session.pseudo.value }.also { opened = it }
        }

    @Synchronized
    override fun onSessionEnded() {
        opened?.disk?.close()
        opened = null
    }

    @Synchronized
    override fun onAccountDeleted(account: AccountKey) {
        if (opened?.disk?.owner == account.name.toLongOrNull()) onSessionEnded()
    }

    suspend fun erase(id: Long) = CardDisk.erase(device.files(id), id)

    fun start(entries: Flow<Int>, startedAt: Long, waiting: (Long) -> List<CardPrint>) {
        device.scope.launch {
            session.account.collect { account ->
                val owner = account?.name?.toLongOrNull() ?: return@collect

                current.disk.takeIf { it.owner == owner }?.access { sweep(startedAt, waiting(owner)) }
            }
        }

        device.scope.launch {
            combine(session.account, entries) { account, _ -> account?.name?.toLongOrNull() }.collect { id ->
                if (id != null) CardWorker.resume(device.context, id)
            }
        }
    }

    suspend fun deliver(id: Long): Boolean {
        val active = current

        return active.disk.owner != id || !active.disk.active || active.sync()
    }
}
