package com.novelrealm.mobile.app.notify.delivery

import android.content.Context
import com.novelrealm.mobile.app.notify.direct.DirectAlertSync
import com.novelrealm.mobile.app.notify.direct.DirectMessageNotifier
import com.novelrealm.mobile.app.notify.direct.DirectPush
import com.novelrealm.mobile.app.notify.direct.MessageDeliveryWorker
import androidx.work.WorkerFactory
import com.novelrealm.mobile.app.notify.catchup.NotificationCatchUp
import com.novelrealm.mobile.app.notify.catchup.NotificationShade
import com.novelrealm.mobile.app.notify.catchup.PushScheduler
import com.novelrealm.mobile.app.notify.catchup.PushWorkerFactory
import com.novelrealm.mobile.app.notify.display.PushNotifier
import com.novelrealm.mobile.app.notify.display.createPushChannels
import com.novelrealm.mobile.app.notify.display.deviceChannels
import com.novelrealm.mobile.app.notify.display.pushMessageOf
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.live.BellChange
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.notification.OpenedPushRepository
import com.novelrealm.mobile.core.data.notification.PushDeviceRepository
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

private const val CHANGE_WINDOW_MS = 500L

/**
 * What the push notifications need of the container, which the application hands over. [sync] takes the server's
 * `sync` push, which says another device of the account pushed: a pull, never a notification.
 */
data class PushSources(
    val session: SessionStore,
    val notifications: NotificationRepository,
    val store: PushStore,
    val devices: PushDeviceRepository,
    val conversations: () -> ConversationRepository,
    val restrictions: Flow<RestrictionChange>,
    val answeredRequests: Flow<Long>,
    val alertChanges: Flow<Unit>,
    val bellChanges: Flow<BellChange?>,
    val sync: (Map<String, String>) -> Boolean = { false },
)

/**
 * The push notifications of the app, wired by the application from its container once something needs them. The
 * messaging service and the workers, which Android creates itself, reach them through [PushComponentsOwner], as a
 * ViewModel factory reaches the container.
 */
class PushComponents(
    context: Context,
    sources: PushSources,
    private val scope: CoroutineScope,
) {

    private val appContext: Context = context
    private val session = sources.session
    private val notifications = sources.notifications
    private val store = sources.store
    private val sync = sources.sync
    private val conversations = sources.conversations
    private val notifier = PushNotifier(appContext) { session.account.value }
    private val scheduler = PushScheduler(appContext)
    private val direct = DirectMessageNotifier(appContext) { MessageDeliveryWorker.enqueue(appContext, it) }
    private val directSync = DirectAlertSync(session, conversations, store, direct)
    private val restrictions = sources.restrictions
    private val answeredRequests = sources.answeredRequests
    private val alertChanges = sources.alertChanges
    private val bellChanges = sources.bellChanges

    val handler = PushHandler(session, store, onChange = ::onPushChange) { scheduler.catchUp(null, urgent = true) }
    val openedPushRepository = OpenedPushRepository(notifications, session, scope) { conversations().get(it) }

    private val catchUp = NotificationCatchUp(notifications, store, session, direct::visible, notifier::show)
    private val bell = BellWatch(notifications, store, { scheduler.catchUp(null) }, scheduler::reconcileShade)

    val workerFactory: WorkerFactory = PushWorkerFactory(
        catchUp,
        NotificationShade(
            notifications,
            notifier::posted,
            notifier::dismissRead,
            renew = { notifier.renew(pushMessageOf(it, session.userId())) },
            directSync::reconcile,
        ),
    )

    private val pushSession = PushSession(
        session = session,
        devices = sources.devices,
        channels = { deviceChannels(appContext) },
        prepare = catchUp::prepare,
        onSessionChange = { signedIn ->
            scheduler.followSession(signedIn)

            if (signedIn) scheduler.catchUp(null) else synchronized(direct) { notifier.clearAccount() }
        },
    )

    // A push can reach the messaging service before the application started the rest: its channel must exist.
    init {
        createPushChannels(appContext)
    }

    fun start() {
        pushSession.start(scope)
        scope.launch {
            bellChanges.conflate().collect { change ->
                if (session.isAuthenticated.value) bell.changed(change)

                delay(CHANGE_WINDOW_MS)
            }
        }

        scope.launch {
            val reads = conversations().readConversations.map { Unit }

            merge(reads, alertChanges).conflate().collect {
                if (!directSync.reconcile()) scheduler.direct()
                delay(CHANGE_WINDOW_MS)
            }
        }

        scope.launch {
            restrictions.filter { it.blocks }.collect {
                direct.blocked(it.memberId)
                scheduler.direct()
            }
        }

        // The server drops the notice of an answered request: the bell, the inbox and the shade read it again.
        scope.launch { answeredRequests.collect { notifications.refresh(localRead = true) } }

        scope.launch {
            // Remote workers reconcile their own snapshot. Only local receipts need another job.
            notifications.localReads.collect { revision ->
                if (revision > 0 && session.isAuthenticated.value) scheduler.reconcileShade()
            }
        }
    }

    fun enterConversation(id: Long) {
        direct.enter(id)
        scope.launch { notifications.readTarget("CONVERSATION", id) }
    }

    /** Viewing a request silences its displayed messages here without sending read receipts to the stranger. */
    fun viewedRequest(id: Long, message: Long) {
        session.userId()?.let { store.recordDirect(it, id, message) }
    }

    fun leaveConversation(id: Long) {
        direct.leave(id)
        scheduler.direct()
    }

    private fun onPushChange() {
        scheduler.reconcileShade()
        scope.launch { notifications.heard() }
    }

    fun onMessage(data: Map<String, String>) {
        when {
            data["sync"] == "direct-messages" -> {
                val account = session.userId()

                if (account != null && account == data["recipientId"]?.toLongOrNull()) scheduler.direct()
            }
            sync(data) -> Unit
            data["payloadType"] != "DIRECT_MESSAGE" -> handler.onMessage(data)
            else -> DirectPush.parse(data, session.userId())?.let(::deliverDirect)
        }
    }

    private fun deliverDirect(push: DirectPush) {
        // A delayed payload may already have been read, edited or withdrawn. Only display verified previews.
        store.startDirect(push.recipientId, push.messageId - 1, push.conversationId)
        scheduler.direct(urgent = true)
    }

    fun onNewToken() {
        scope.launch { pushSession.onNewToken() }
    }

    fun onMissedMessages() {
        scheduler.catchUp(after = store.highestSeq.value)
    }

    fun onAppVisible() {
        scope.launch {
            if (session.isAuthenticated.value) {
                scheduler.catchUp(null)
            }

            pushSession.onAppVisible()
        }
    }
}

/** What the application implements, so that the entry points Android creates find the push notifications. */
interface PushComponentsOwner {
    val pushComponents: PushComponents
}
