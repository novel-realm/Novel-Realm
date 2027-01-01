package com.novelrealm.mobile.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.work.WorkManager
import com.novelrealm.client.api.AnnotationAnchorApi
import com.novelrealm.client.api.AuthApi
import com.novelrealm.client.api.ChapterCommentApi
import com.novelrealm.client.api.ChapterCommentFeedbackApi
import com.novelrealm.client.api.ChapterLiveApi as ChapterLiveRemoteApi
import com.novelrealm.client.api.ChapterMentionApi
import com.novelrealm.client.api.GifApi
import com.novelrealm.client.api.GifFavoriteApi
import com.novelrealm.client.api.MemberAlertsApi
import com.novelrealm.client.api.MemberCommentsApi
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberStatsApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.MessagingCandidateApi
import com.novelrealm.client.api.MessagingSettingsApi
import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.api.NotificationApi
import com.novelrealm.client.api.NovelApi
import com.novelrealm.client.api.PassageActivityApi
import com.novelrealm.client.api.PassageCommentApi
import com.novelrealm.client.api.PassageMentionApi
import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.api.PushDeviceApi
import com.novelrealm.client.api.ReactionFrequencyApi
import com.novelrealm.client.api.ReleaseApi
import com.novelrealm.client.api.ReviewApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialInboxApi
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.accountdata.AccountStores
import com.novelrealm.mobile.core.data.accountdata.ErasureNotes
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.accountdata.SignOut
import com.novelrealm.mobile.core.data.accountdata.accountJobTag
import com.novelrealm.mobile.core.data.accountdata.endSessionCutShort
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.card.prints.export.CardExport
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.shown.PlainCards
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.category.CategorySettings
import com.novelrealm.mobile.core.data.cleanup.CleanupRepository
import com.novelrealm.mobile.core.data.communitybook.CommunityBooks
import com.novelrealm.mobile.core.data.communitybook.CommunityBooksInput
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.GifFavoritesRepository
import com.novelrealm.mobile.core.data.discussion.GifFavoritesStore
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.download.manager.Downloads
import com.novelrealm.mobile.core.data.download.manager.DownloadsInput
import com.novelrealm.mobile.core.data.emoji.EmojiCatalogStore
import com.novelrealm.mobile.core.data.emoji.ReactionFrequencyStore
import com.novelrealm.mobile.core.data.emoji.ReactionPaletteRepository
import com.novelrealm.mobile.core.data.inbox.InboxRepository
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository
import com.novelrealm.mobile.core.data.language.AppLanguageStore
import com.novelrealm.mobile.core.data.library.shelf.CategoryEdits
import com.novelrealm.mobile.core.data.library.shelf.LibraryComponent
import com.novelrealm.mobile.core.data.library.shelf.LibraryEdits
import com.novelrealm.mobile.core.data.library.shelf.LibraryReads
import com.novelrealm.mobile.core.data.libraryupdate.work.LibraryUpdateInput
import com.novelrealm.mobile.core.data.libraryupdate.work.LibraryUpdateInteractors
import com.novelrealm.mobile.core.data.libraryupdate.work.LibraryUpdateRemote
import com.novelrealm.mobile.core.data.libraryupdate.work.LibraryUpdates
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.live.ChapterLiveRepository
import com.novelrealm.mobile.core.data.live.FollowedChapterLiveApi
import com.novelrealm.mobile.core.data.live.LiveStreamTap
import com.novelrealm.mobile.core.data.live.OkHttpLiveStream
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxStore
import com.novelrealm.mobile.core.data.messageoutbox.OutboxServices
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.messages.MessagingSettingsRepository
import com.novelrealm.mobile.core.data.messages.messagingStream
import com.novelrealm.mobile.core.data.messagework.WorkManagerMessageWork
import com.novelrealm.mobile.core.data.notification.FirebasePushTokenSource
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.notification.PushDeviceRepository
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.novelpage.NovelInteractors
import com.novelrealm.mobile.core.data.novelpage.NovelPages
import com.novelrealm.mobile.core.data.novelpage.NovelRemote
import com.novelrealm.mobile.core.data.outbox.OutboxSteps
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.preferences.OwnAvatarStore
import com.novelrealm.mobile.core.data.preferences.OwnBannerStore
import com.novelrealm.mobile.core.data.profile.MemberAlertsRepository
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.readersearch.RecentReaderStore
import com.novelrealm.mobile.core.data.release.ReleaseRepository
import com.novelrealm.mobile.core.data.release.ReleaseStore
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.session.InstallationStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.session.profile
import com.novelrealm.mobile.core.data.startup.AppFolders
import com.novelrealm.mobile.core.data.startup.StartupReads
import com.novelrealm.mobile.core.data.synccover.EditCustomCover
import com.novelrealm.mobile.core.data.synccover.PickedCover
import com.novelrealm.mobile.core.data.syncgraph.ProfileFollowers
import com.novelrealm.mobile.core.data.syncgraph.SyncGraph
import com.novelrealm.mobile.core.data.syncgraph.SyncNetwork
import com.novelrealm.mobile.core.data.syncgraph.SyncSignals
import com.novelrealm.mobile.core.data.syncgraph.SyncSources
import com.novelrealm.mobile.core.data.syncpreference.AccountSettings
import com.novelrealm.mobile.core.data.syncschedule.AppForeground
import com.novelrealm.mobile.core.data.syncschedule.SpoilerFlush
import com.novelrealm.mobile.core.data.updates.UpdatesFilters
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.preference.account.SettingsFiles
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import retrofit2.create

/**
 * The object graph of the app, built lazily by hand: the HTTP client, the APIs, the repositories and the stores.
 * `NovelRealmApp` creates it once; a ViewModel factory reaches it with [appContainer].
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    /** For the writes that must outlive their ViewModel, such as the progress saved when the reader closes. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val folders = AppFolders(appContext)

    /** What the first screens read from the disk, read off the main thread as the app starts. */
    val startupReads by lazy {
        StartupReads(appScope, Dispatchers.IO, listOf<() -> Unit>(folders::resolve, { accountSettings.load() },
            { ownBannerStore }, { ownAvatarStore }, { releaseStore.dismissedVersion() }, { pushStore },
            { composer.outbox }, { messageOutbox }))
    }

    internal val cards by lazy { buildCards(appContext) }

    private val printSender = PrintSender { quoteId, print -> cards.current.attach(quoteId, print) }

    val cardStore: CardStore get() = cards.current.store
    val cardPrints: CardPrints get() = cards.current.prints
    val cardStyles: CardStyles get() = cards.current.styles

    val cardMediaRepository by lazy { CardMediaRepository(appContext, Dispatchers.IO) }
    val plainCards by lazy { PlainCards(cardMediaRepository, network.imageDecodes) }
    val cardExport by lazy { CardExport(::cardPrints, plainCards, cardMediaRepository) }

    private val erasureNotes by lazy { ErasureNotes(appContext) }

    private val tokenStore: TokenStore by lazy { TokenStore(appContext).also { endSessionCutShort(it, erasureNotes) } }

    // Each holder of what belongs to the account registers as the container builds it: see SessionScoped. The data of
    // the accounts registers before the first request, which may answer that the account was deleted elsewhere.
    val sessionStore: SessionStore by lazy { SessionStore(tokenStore).also { it.register(accountData) } }

    /** What the phone keeps of its accounts; a new store kept by account joins this list. */
    val accountData: LocalAccountData by lazy {
        val stores = accountStores(appContext, { accountSettings.forget(it) }, { messagingCache.forget(it) })

        LocalAccountData(erasureNotes, { database.profileFiles }, stores, { sessionStore.userId() },
            { block -> appScope.launch { sync.switcher.betweenSwitches(block) } }, Dispatchers.IO)
    }

    private val accountSettings by lazy {
        AccountSettings(SettingsFiles(appContext), database.phoneDatabases, sessionStore, appScope)
    }

    // Mihon's preferences: one store, and the classes that name its keys. The store keeps each key in the file of the
    // account signed in, or of the phone, read from memory; the allow-listed ones also go, stamped, into the profile
    // of the account, which the sync carries.
    internal val preferenceStore: PreferenceStore get() = accountSettings.store

    val uiPreferences by lazy { UiPreferences(preferenceStore) }
    val dateFormat by lazy { uiPreferences.dateFormat.stateIn(appScope) }
    val readerPreferences by lazy { ReaderPreferences(preferenceStore) }
    val libraryPreferences by lazy { LibraryPreferences(preferenceStore) }
    val updatesPreferences by lazy { UpdatesPreferences(preferenceStore) }
    val sourcePreferences by lazy { SourcePreferences(preferenceStore) }
    val downloadPreferences by lazy { DownloadPreferences(preferenceStore) }
    val updatesFilters by lazy { UpdatesFilters(updatesPreferences, interactors.getCategories.subscribe()) }
    val basePreferences by lazy { BasePreferences(preferenceStore) }
    val networkPreferences by lazy { NetworkPreferences(preferenceStore, BuildConfig.DEBUG) }

    private fun categorySettings(profile: ProfileKey) = accountSettings.of(profile).let {
        CategorySettings(LibraryPreferences(it), DownloadPreferences(it), UpdatesPreferences(it))
    }

    private val messagingCache by lazy {
        MessagingCacheStore(File(folders.files, "messaging"), sessionStore::userId, network.json, Dispatchers.IO)
    }

    val conversationRepository by lazy { ConversationRepository(retrofit.create(), messagingCache) }
    val messageRepository by lazy { MessageRepository(retrofit.create(), retrofit.create()) }

    internal val conversationServices by lazy {
        ConversationServices(messageDirectoryRepository, conversationRepository, messageOutbox, postViewer.library)
    }

    internal val messageDrafts by lazy { MessageOutboxStore(composer.localDrafts, sessionStore::userId) }

    internal val messageOutbox by lazy {
        val services = OutboxServices(messageRepository, conversationRepository, printSender)

        MessageOutboxRepository(appScope, messageDrafts, services, WorkManagerMessageWork(appContext),
            sessionStore.isAuthenticated)
            .also(sessionStore::register)
    }

    val messageDirectoryRepository by lazy {
        MessageDirectoryRepository(retrofit.create(MessagingCandidateApi::class.java),
            retrofit.create(MemberFollowApi::class.java), relationshipRepository, profileApi, sessionStore,
            memberRepository)
    }

    val messagingSettingsRepository by lazy {
        MessagingSettingsRepository(retrofit.create(MessagingSettingsApi::class.java))
    }

    private val installation by lazy { InstallationStore(appContext) }

    // The one stream of the app: the discussions of the chapters open in the reader ride on it.
    private val liveStreamTap = LiveStreamTap()
    val bellChanges = liveStreamTap.bellChanges

    val messagingLiveRepository by lazy {
        val stream = OkHttpLiveStream(network.liveClient, BuildConfig.BASE_URL.toHttpUrl(), Dispatchers.IO)
        MessagingLiveRepository(retrofit.create(MessagingStreamApi::class.java),
            liveStreamTap.watch(stream.messagingStream(installation)), network.json, appScope,
            signedIn = sessionStore.isAuthenticated).also(sessionStore::register)
    }

    // A session opened before the app kept the member's id names the member by pseudo until the next sign-in.
    val gifFavoritesRepository by lazy {
        val member = { sessionStore.userId()?.let { "id/$it" } ?: sessionStore.pseudo.value?.let { "pseudo/$it" } }
        val store = GifFavoritesStore(appContext, member())

        GifFavoritesRepository(retrofit.create(GifFavoriteApi::class.java), store, member).also(sessionStore::register)
    }

    fun recentReaderStore() = RecentReaderStore(appContext, sessionStore)

    internal val network: AppNetwork by lazy {
        AppNetwork(tokenStore, sessionStore, folders.cache, beforeGated = SpoilerFlush { sync.scheduler.flush() })
    }

    private val retrofit get() = network.retrofit

    // The sites are reached apart from the API: their client never carries the member's token or the API's cookies.
    // The index of the extensions and the sources read the sites with it alone.
    private val extensions by lazy {
        ExtensionsGraph(appContext, folders, appScope, sourcePreferences, networkPreferences) { foreground.shown.value }
    }

    private val syncSignals: SyncSignals = SyncSignals({ sync.dirtySignal.dirty() }, { sync.scheduler.requestSync() })

    // Lazy: the graph starts a job that reaches the preferences, which reach this graph back, on another thread.
    val database by lazy { DatabaseGraph(appContext, appScope, syncSignals) { extensions.sourceRegistry.rows } }

    // The sync of the reading database, the switch of profile, and their jobs.
    val sync: SyncGraph by lazy {
        val api = SyncNetwork(network.retrofit, network.json)

        SyncGraph(SyncSources(appContext, appScope, Dispatchers.IO, database.syncDatabase, api, sessionStore),
            ProfileFollowers(::categorySettings) { accountData })
    }

    // The custom cover of a library novel, chosen on the novel page and carried by the sync (decision D12 B).
    val editCustomCover by lazy {
        EditCustomCover(sync.customCovers, database.novelRepository,
            PickedCover(appContext, cardMediaRepository, Dispatchers.IO), sync::requestCoverUpload, Dispatchers.IO)
    }

    val interactors: ReadingInteractors by lazy {
        val preferences = InteractorPreferences(libraryPreferences, sourcePreferences)

        ReadingInteractors(database, preferences, { downloads }) {
            novelPages.requestLink(it, LinkReason.LIBRARY)
        }
    }

    val downloads by lazy {
        val input = DownloadsInput(database.profiles, database.phoneDatabases, downloadPreferences, libraryPreferences,
            basePreferences) {
            sourceRegistry
        }

        Downloads(appContext, input, appScope, Dispatchers.IO)
    }

    val cleanup by lazy {
        CleanupRepository(database.handler, database.chapterRepository, database.historyRepository,
            database.novelCategoryRepository) { id, chapters ->
            downloads.downloadedChapters.of(id, chapters)
        }
    }

    val novelPages by lazy {
        NovelPages(appContext, database.handler, with(interactors) { NovelInteractors(toggleFavorite, setReadStatus,
            updateChapter, setNovelChapterFlags, setNovelDefaultChapterFlags, updateNovelNotes, updateNovel,
            getCategories, setNovelCategories, updateNovelFromRemote, syncChaptersWithSource, insertServerChapters) },
            NovelRemote(sourceRegistry, sessionStore.isAuthenticated, retrofit, database.novelWriteLocks,
                libraryPreferences, appScope, sync.scheduler::requestSync) { downloads.listing })
    }

    val libraryUpdates by lazy {
        with(interactors) {
            LibraryUpdates(appContext, LibraryUpdateInput({ sessionStore.account.value.profile }, database.profiles,
                database.handler, libraryPreferences,
                downloadPreferences, appScope), LibraryUpdateInteractors(getLibraryNovel, getNovel, getCategories,
                getChaptersByNovelId, updateNovelFromRemote, insertServerChapters, setReadStatus),
                LibraryUpdateRemote({ sourceRegistry }, sessionStore.isAuthenticated, retrofit,
                    sync.scheduler::requestSync, novelPages::requestLink) { downloads.manager })
        }
    }

    val library by lazy {
        with(interactors) {
            LibraryComponent(LibraryReads(getLibraryNovel, getCategories, getNextChapters) { downloads.listing },
                LibraryEdits(setNovelCategories, updateNovel, setReadStatus, setSortModeForCategory,
                    database.coverCache),
                CategoryEdits(createCategoryWithName, renameCategory, reorderCategory, deleteCategory,
                    resetCategoryFlags),
                database.sourceRepository, Dispatchers.Default)
        }
    }

    val siteNetwork get() = extensions.network

    /** The calls of the images: those of the API share its connections, those of a site go through its source. */
    val imageCalls: Call.Factory by lazy { extensions.imageCalls(network.downloadClient) }
    val sourceClients get() = extensions.sourceClients
    val memberCheckStore get() = extensions.memberCheckStore
    val siteChecks get() = extensions.siteChecks
    val siteBrowsingStore get() = extensions.browsingStore
    val extensionIndexRepository get() = extensions.indexRepository
    val sourceRegistry get() = extensions.sourceRegistry
    val extensionManager get() = extensions.manager
    val repositoryStore get() = extensions.repositories
    val extensionUpdates get() = extensions.updates
    val extensionUpdateCount get() = extensions.updateCount
    val sourceListRepository get() = extensions.sourceListRepository
    val extensionListRepository get() = extensions.extensionListRepository
    val explorer by lazy { explorer(extensions, database, interactors) }
    val sourceBrowseRepository get() = explorer.sourceBrowseRepository
    val globalSearchRepository get() = explorer.globalSearchRepository
    val migrationPickStore get() = extensions.migrationPickStore
    val candidateRepository get() = explorer.candidateRepository
    val migrations by lazy { migrations(extensions, database, interactors, novelPages::requestLink) }

    private val novelApi: NovelApi by lazy { retrofit.create(NovelApi::class.java) }
    private val authApi: AuthApi by lazy { retrofit.create(AuthApi::class.java) }
    private val passageActivityApi: PassageActivityApi by lazy { retrofit.create(PassageActivityApi::class.java) }
    private val passageCommentApi: PassageCommentApi by lazy { retrofit.create(PassageCommentApi::class.java) }
    private val profileApi: ProfileApi by lazy { retrofit.create(ProfileApi::class.java) }
    private val notificationApi: NotificationApi by lazy { retrofit.create(NotificationApi::class.java) }
    private val socialInbox by lazy { retrofit.create(SocialInboxApi::class.java) }

    val authRepository: AuthRepository by lazy {
        AuthRepository(authApi, sessionStore, unregisterDevice = pushDeviceRepository::unregister)
    }

    val signOut by lazy { SignOut(authRepository, sessionStore, tokenStore, accountData, appScope) }

    /** The books the community names, opened on the phone's database, and the pickers of its own novels. */
    val communityBooks by lazy {
        CommunityBooks(CommunityBooksInput(database.handler, database.novelWriteLocks, { novelApi },
            novelPages::requestLink) { sync.scheduler.flush() })
    }

    val commentRepository: CommentRepository by lazy {
        CommentRepository(retrofit.create(ChapterCommentApi::class.java),
            retrofit.create(ChapterCommentFeedbackApi::class.java))
    }

    val quoteRepository by lazy { buildQuoteRepository() }

    val passageRepository: PassageRepository by lazy {
        PassageRepository(passageActivityApi, passageCommentApi).also { sessionStore.register(it.activities) }
    }

    val anchorRepository by lazy { AnchorRepository(retrofit.create(AnnotationAnchorApi::class.java)) }

    val reviewRepository by lazy {
        ReviewRepository(retrofit.create(ReviewApi::class.java), socialPublicationRepository.changes,
            relationshipRepository.restrictionChanges, rated = { novel, summary ->
                database.linkRepository.setRating(novel, summary.average.takeIf { summary.count > 0 }, summary.count)
            }, announce = socialPublicationRepository::announce)
    }

    private val memberProfiles by lazy { retrofit.create(MemberProfileApi::class.java) }

    private val socialFeed by lazy { retrofit.create(SocialFeedApi::class.java) }
    val composer: PublishingGraph by lazy {
        // The cards open when a post leaves, not here: their quotes follow the posts of this graph.
        PublishingGraph(appContext, retrofit, socialFeed, appScope, sessionStore,
            OutboxSteps(printSender, communityBooks.links::await))
    }

    val postViewer by lazy { buildPostViewer() }

    val socialPublicationRepository get() = composer.publications

    val memberAlertsRepository by lazy { MemberAlertsRepository(retrofit.create(MemberAlertsApi::class.java)) }
    val memberRepository by lazy { MemberRepository(memberProfiles, socialFeed, sessionStore::userId) }
    val profileContentRepository by lazy { ProfileContentRepository(socialFeed,
        socialPublicationRepository, retrofit.create(MemberCommentsApi::class.java),
        retrofit.create(MemberStatsApi::class.java), memberProfiles) }

    val relationshipRepository by lazy {
        RelationshipRepository(retrofit.create(MemberFollowApi::class.java),
            retrofit.create(MemberSafetyApi::class.java), retrofit.create(MemberSuggestionApi::class.java)) { id ->
            recentReaderStore().forget(id)
        }
    }

    val userRepository: UserRepository by lazy {
        val chapterMentionApi = retrofit.create(ChapterMentionApi::class.java)
        val passageMentionApi = retrofit.create(PassageMentionApi::class.java)

        UserRepository(profileApi, chapterMentionApi, passageMentionApi, ownBannerStore, ownAvatarStore)
            .also(sessionStore::register)
    }

    val ownBannerStore: OwnBannerStore by lazy { OwnBannerStore(appContext) }
    val foreground by lazy { AppForeground() }
    val ownAvatarStore: OwnAvatarStore by lazy { OwnAvatarStore(appContext) }

    private val inboxUnread by lazy { InboxUnreadRepository(socialInbox) }
    val notificationRepository: NotificationRepository by lazy {
        NotificationRepository(notificationApi, inboxUnread).also(sessionStore::register)
    }

    val inboxRepository by lazy { InboxRepository(inboxUnread, notificationRepository) }

    internal val discussionUpdates by lazy {
        DiscussionUpdatesRepository(chapterLiveRepository, notificationRepository,
            relationshipRepository.restrictionChanges, relationshipRepository.reportedComments)
    }

    internal val discussionStores by lazy {
        DiscussionStores(userRepository, gifRepository, appScope, gifFavoritesRepository)
    }

    val reader by lazy { ReaderGraph(this, appContext, extensions.chapterCache) }

    /**
     * Builds on a worker what the panels of the reader build when they first compose: the emoji habits and the
     * favourite GIFs decoded from their preferences, and the clients of the comments, passages and quotes. The reader
     * calls it while its chapter loads, so that the frame that shows the text does not read the disk.
     */
    fun prepareReader() {
        appScope.launch {
            reactionPaletteRepository
            discussionStores
            commentRepository
            passageRepository
            anchorRepository
            quoteRepository
        }
    }

    val gifRepository: GifRepository by lazy { GifRepository(retrofit.create(GifApi::class.java)) }
    val reactionPaletteRepository by lazy {
        val habits = ReactionFrequencyStore(appContext).also(sessionStore::register)

        ReactionPaletteRepository(retrofit.create(ReactionFrequencyApi::class.java),
            EmojiCatalogStore(appContext, Dispatchers.IO), habits)
    }

    val chapterLiveRepository: ChapterLiveRepository by lazy {
        val chapters = retrofit.create(ChapterLiveRemoteApi::class.java)
        val device = suspend { withContext(Dispatchers.IO) { installation.id() } }

        ChapterLiveRepository(
            liveApi = FollowedChapterLiveApi(liveStreamTap, messagingLiveRepository.events,
                follow = { chapterId -> safeApiCall { chapters.follow(chapterId, device()) } },
                unfollow = { chapterId -> safeApiCall { chapters.unfollow(chapterId, device()) } },
                scope = appScope),
            scope = appScope,
        )
    }

    val releaseRepository: ReleaseRepository by lazy {
        ReleaseRepository(
            releaseApi = retrofit.create(ReleaseApi::class.java),
            downloadClient = network.downloadClient,
            downloadDirectory = File(folders.cache, ReleaseRepository.DOWNLOAD_FOLDER),
            ioDispatcher = Dispatchers.IO,
            installedVersion = BuildConfig.VERSION_NAME,
        )
    }

    val releaseStore: ReleaseStore by lazy { ReleaseStore(appContext) }

    val pushStore: PushStore by lazy { PushStore(appContext) }

    val appLanguageStore: AppLanguageStore by lazy { AppLanguageStore(appContext) }

    val pushDeviceRepository: PushDeviceRepository by lazy {
        PushDeviceRepository(
            pushDeviceApi = retrofit.create(PushDeviceApi::class.java),
            tokens = FirebasePushTokenSource(appContext),
            store = pushStore,
            appVersion = BuildConfig.VERSION_NAME,
            syncDeviceId = { database.profiles.session.value?.deviceId },
        )
    }
}

private fun AppContainer.accountStores(
    appContext: Context,
    forgetSettings: suspend (Long) -> Unit,
    forgetMessages: suspend (Long) -> Unit,
) = AccountStores(own = listOf<suspend (Long) -> Unit>(
    { id -> database.deviceIdentity.forget(ProfileKey.Account(id)) },
    { id -> WorkManager.getInstance(appContext).cancelAllWorkByTag(accountJobTag(id)) },
    { id -> ownAvatarStore.forget(id) },
    { id -> ownBannerStore.forget(id) },
    { id -> RecentReaderStore(appContext, id).clear() },
    { id -> GifFavoritesStore(appContext, null).forget("id/$id") },
    { id -> ReactionFrequencyStore(appContext).forget(id) },
    forgetSettings,
    { id -> composer.forget(id) },
    { id -> messageDrafts.forget(id) },
    { id -> cards.erase(id) },
    forgetMessages,
    { sync.customCovers.forgetUnnamed(database.phoneDatabases) },
), shared = listOf(
    { downloads.storage.deleteAllDownloads() },
    { downloads.storage.clearChapterCache() },
    { database.coverCache.clear() },
    { siteBrowsingStore.forgetSites() },
))

/** What the application implements, so that a ViewModel factory finds the container without importing the app. */
interface AppContainerOwner {
    val appContainer: AppContainer
}

/** The container of the application, from the extras a ViewModel factory receives. */
fun CreationExtras.appContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as AppContainerOwner).appContainer
