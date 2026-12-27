package com.novelrealm.module.notification.bell;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.bell.NotificationRepository.ChapterTitleProjection;
import com.novelrealm.module.notification.bell.NotificationRepository.ShownActorProjection;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.read.NotificationReadResponse;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.PageResponse;

/** The bell of the signed-in user: its pages, its badge, and marking it read. */
@Service
public class NotificationService {

    public static final int BELL_LOCK = NotificationRepository.BELL_LOCK;

    /** A reaction quotes the recipient's writing. In other lines the actor wrote the quoted comment. */
    public static final String OPEN_EXCERPT = """
            spoiler_excerpt_open(:viewer, CASE WHEN n.type = 'REACTION' THEN n.user_id ELSE n.actor_id END,
                n.chapter_id, comment_marked(n.comment_kind, n.comment_id))""";

    /** Who a notification {@code n} names: for reactions the latest of those who still show, else anyone of them. */
    public static final String SHOWN_ACTOR = """
            CASE WHEN n.type = 'REACTION' THEN (SELECT reactor FROM notification_reactors(n.id, n.user_id) reactor
                ORDER BY reactor = n.actor_id DESC, reactor LIMIT 1) ELSE n.actor_id END""";
    /** How many people a notification {@code n} is about. */
    public static final String PEOPLE = """
            CASE WHEN n.type = 'REACTION' THEN (SELECT CAST(count(*) AS integer) FROM notification_reactors(n.id, n.user_id))
                ELSE 1 END""";

    /**
     * A notification whose comment the team hid leaves the bell until the comment is back. Its columns are named alone:
     * the restriction of {@link NotificationEntity} gives them their table.
     */
    public static final String COMMENT_NOT_HIDDEN = """
            (NOT EXISTS (SELECT 1 FROM chapter_comment hidden WHERE comment_kind = 'CHAPTER_COMMENT'
                AND hidden.id = comment_id AND hidden.hidden_at IS NOT NULL)
            AND NOT EXISTS (SELECT 1 FROM passage_annotation hidden WHERE comment_kind = 'PASSAGE_COMMENT'
                AND hidden.id = comment_id AND hidden.hidden_at IS NOT NULL))""";

    private final NotificationRepository notificationRepository;
    private final UserDirectoryService userDirectory;
    private final NovelCatalogService novelCatalog;
    private final LocatorService locators;
    private final ApplicationEventPublisher events;

    NotificationService(
            NotificationRepository notificationRepository,
            UserDirectoryService userDirectory,
            NovelCatalogService novelCatalog,
            LocatorService locators,
            ApplicationEventPublisher events) {
        this.notificationRepository = notificationRepository;
        this.userDirectory = userDirectory;
        this.novelCatalog = novelCatalog;
        this.locators = locators;
        this.events = events;
    }

    /**
     * Each notification with the names of its actor, novel and chapter, read in one batch per page. Without
     * {@code after}, the newest first by pages, as the bell scrolls. With {@code after}, only the notifications that
     * came, or grew, since the client last saw that seq, the oldest first: the client moves its cursor to the last seq
     * of the page and asks again, so that none is skipped however many came.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Page<NotificationResponse> list(String email, boolean unreadOnly, @Nullable Long after, int page, int size) {
        Long userId = userDirectory.requireIdByEmail(email);
        Pageable pageable = PageResponse.boundedRequest(page, size);

        // Older apps explicitly ask for after=0 with unreadOnly=false to seed their cursor from the newest row.
        boolean catchUp = after != null && (after > 0 || (after == 0 && unreadOnly));
        Page<NotificationEntity> notifications = catchUp
                ? notificationRepository.findForUserAfter(userId, Objects.requireNonNull(after), unreadOnly, pageable)
                : notificationRepository.findForUser(userId, unreadOnly, pageable);
        PageLabels labels = labelsOf(notifications.getContent());

        return notifications.map(labels::describe);
    }

    /** @throws ApiException when the notification is not one of the user's */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    NotificationResponse get(String email, Long notificationId) {
        Long userId = userDirectory.requireIdByEmail(email);
        NotificationEntity notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_NOT_FOUND));

        return labelsOf(List.of(notification)).describe(notification);
    }

    /** A notification as its user sees it, for the push that announces it; empty once it is gone. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<NotificationResponse> find(Long notificationId) {
        return notificationRepository.findById(notificationId)
                .filter(row -> !notificationRepository.findUnreadIds(row.getUserId(), List.of(notificationId)).isEmpty())
                .map(notification -> labelsOf(List.of(notification)).describe(notification));
    }

    @Transactional(readOnly = true)
    long unreadCount(String email) {
        return notificationRepository.countByUserIdAndReadFalse(userDirectory.requireIdByEmail(email));
    }

    /** The badge of a user, for the stream of their bell. */
    @Transactional(readOnly = true)
    public long unreadCountOf(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    /** The highest seq of the notifications of a user, 0 when they have none: what a client up to date holds. */
    @Transactional(readOnly = true)
    public long latestSeqOf(Long userId) {
        return notificationRepository.findLatestSeq(userId);
    }

    @Transactional(readOnly = true)
    List<Long> unreadIds(String email, List<Long> ids) {
        return notificationRepository.findUnreadIds(userDirectory.requireIdByEmail(email), ids);
    }

    @Transactional
    NotificationReadResponse markCommentRead(String email, SourceKind kind, Long commentId) {
        Long userId = lockBell(email);
        int marked = notificationRepository.markCommentRead(userId, kind, commentId);

        return readResult(userId, marked);
    }

    private NotificationReadResponse readResult(Long userId, int marked) {
        announceRead(userId, marked);

        return new NotificationReadResponse(marked, notificationRepository.countByUserIdAndReadFalse(userId));
    }

    /**
     * Marks one notification of the user as read.
     *
     * @throws ApiException when the notification is not one of the user's
     */
    @Transactional
    public void markRead(String email, Long notificationId) {
        Long userId = lockBell(email);
        NotificationEntity notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_NOT_FOUND));

        if (!notification.isRead()) {
            notification.markRead();
            events.publishEvent(new NotificationReadEvent(userId));
        }
    }

    @Transactional
    public void markAllRead(String email) {
        Long userId = lockBell(email);
        announceRead(userId, notificationRepository.markAllRead(userId));
    }

    /** For the merged inbox, which holds the lock already and signals its two halves at once. */
    @Transactional
    public int markAllReadOf(long userId) {
        return notificationRepository.markAllRead(userId);
    }

    /** All inbox writers for a member share this lock when allocating sequence numbers. */
    @Transactional
    public boolean lockActive(long recipient) {
        if (!notificationRepository.lockActiveRecipient(recipient)) {
            return false;
        }

        lockForUser(recipient);

        return true;
    }

    @Transactional
    public void lockForUser(long userId) {
        notificationRepository.lockBellOf(userId);
    }

    @Transactional(readOnly = true)
    public Set<Long> eligibleSocialSequences(Long[] ids, Long[] recipients, Long[] sequences) {
        return notificationRepository.findEligibleSocialSequences(ids, recipients, sequences);
    }

    private Long lockBell(String email) {
        Long userId = userDirectory.requireIdByEmail(email);
        notificationRepository.lockBellOf(userId);

        return userId;
    }

    private void announceRead(Long userId, int marked) {
        if (marked > 0) {
            events.publishEvent(new NotificationReadEvent(userId));
        }
    }

    private PageLabels labelsOf(List<NotificationEntity> notifications) {
        Map<Long, ShownActorProjection> shown = notifications.isEmpty() ? Map.of() : notificationRepository
                .findShownActors(idsOf(notifications, NotificationEntity::getId)).stream()
                .collect(Collectors.toMap(ShownActorProjection::getId, Function.identity()));
        Set<Long> actorIds = shown.values().stream().map(ShownActorProjection::getActorId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> novelIds = idsOf(notifications, NotificationEntity::getNovelId);
        Set<Long> chapterIds = idsOf(notifications, NotificationEntity::getChapterId);
        Set<Long> openExcerpts = notifications.isEmpty() ? Set.of() : new HashSet<>(notificationRepository
                .findOpenExcerpts(notifications.getFirst().getUserId(), idsOf(notifications, NotificationEntity::getId)));

        return new PageLabels(shown,
                actorIds.isEmpty() ? Map.of() : userDirectory.cardsByIds(actorIds),
                novelIds.isEmpty() ? Map.of() : novelCatalog.novelsByIds(novelIds),
                chapterIds.isEmpty() ? Map.of() : chapterTitlesByIds(chapterIds), openExcerpts,
                locators.locate(notifications, NotificationEntity::getNovelId, NotificationEntity::getChapterId));
    }

    private Map<Long, ChapterTitleProjection> chapterTitlesByIds(Collection<Long> chapterIds) {
        return notificationRepository.findChapterTitles(chapterIds).stream()
                .collect(Collectors.toMap(ChapterTitleProjection::getId, Function.identity()));
    }

    private static Set<Long> idsOf(
            List<NotificationEntity> notifications, Function<NotificationEntity, @Nullable Long> id) {
        return notifications.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /**
     * Former members keep an anonymous card. An excerpt, and the title of its chapter, show only when the notification
     * is in {@code openExcerpts}. A line withdrawn while its page was read names nobody.
     */
    private record PageLabels(
            Map<Long, ShownActorProjection> shown,
            Map<Long, UserCardProjection> actors,
            Map<Long, NovelResponse> novels,
            Map<Long, ChapterTitleProjection> chapters,
            Set<Long> openExcerpts,
            LocatorProjection located) {

        NotificationResponse describe(NotificationEntity notification) {
            Optional<ShownActorProjection> people = find(shown, notification.getId());
            Optional<UserCardProjection> actor = people.flatMap(named -> find(actors, named.getActorId()));
            Optional<NovelResponse> novel = find(novels, notification.getNovelId());
            Optional<ChapterTitleProjection> chapter = find(chapters, notification.getChapterId());
            boolean open = openExcerpts.contains(notification.getId());

            return new NotificationResponse(
                    notification.getId(),
                    notification.getSeq(),
                    notification.getType(),
                    actor.filter(card -> !card.deleted()).map(UserCardProjection::id).orElse(null),
                    actor.map(UserCardProjection::pseudo).orElse(null),
                    actor.map(UserCardProjection::avatarUrl).orElse(null),
                    novel.map(NovelResponse::id).orElse(null),
                    novel.map(NovelResponse::title).orElse(null),
                    novel.map(NovelResponse::coverImageUrl).orElse(null),
                    chapter.map(ChapterTitleProjection::getId).orElse(null),
                    chapter.map(ChapterTitleProjection::getChapterNumber).orElse(null),
                    chapter.filter(named -> open).map(ChapterTitleProjection::getTitle).orElse(null),
                    notification.getCommentKind(),
                    notification.getCommentId(),
                    notification.getBlockIndex(),
                    open ? notification.getExcerpt() : null,
                    people.map(ShownActorProjection::getPeople).orElse(0),
                    notification.isRead(),
                    notification.getCreatedAt(),
                    novel.isPresent() ? located.novel(notification.getNovelId(), notification.getChapterId()) : null,
                    chapter.map(named -> located.chapter(named.getId(), open)).orElse(null),
                    actor.map(UserCardProjection::deleted).orElse(false));
        }

        private static <T> Optional<T> find(Map<Long, T> labels, @Nullable Long id) {
            return id == null ? Optional.empty() : Optional.ofNullable(labels.get(id));
        }
    }
}
