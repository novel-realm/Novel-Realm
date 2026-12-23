package com.novelrealm.module.notification.bell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.locator.LocatorServiceTest.FixedLocators;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.bell.NotificationRepository.ChapterTitleProjection;
import com.novelrealm.module.notification.bell.NotificationRepository.ShownActorProjection;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.read.NotificationReadResponse;
import com.novelrealm.platform.web.ApiException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final String EMAIL = "alice@example.com";
    private static final long USER_ID = 1L;
    private static final long ACTOR_ID = 2L;
    private static final long NOVEL_ID = 3L;
    private static final long CHAPTER_ID = 4L;
    private static final long NOTIFICATION_ID = 6L;
    private static final long NOTIFICATION_SEQ = 42L;
    private static final int MAX_PAGE_SIZE = 50;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserDirectoryService userDirectory;

    @Mock
    private NovelCatalogService novelCatalog;

    @Mock
    private ApplicationEventPublisher events;

    private final FixedLocators locators = new FixedLocators();

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository, userDirectory, novelCatalog, locators.service(),
                events);
        lenient().when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(USER_ID);
    }

    @Test
    void listNamesTheActorTheNovelAndTheChapterOfEachNotification() {
        bellOf(notification("Bien vu"));
        when(userDirectory.cardsByIds(anyCollection()))
                .thenReturn(Map.of(ACTOR_ID, new UserCardProjection(ACTOR_ID, "Bob", "/uploads/avatars/bob.png")));
        when(novelCatalog.novelsByIds(anyCollection())).thenReturn(Map.of(NOVEL_ID, new NovelResponse(NOVEL_ID, "Le roman", "Author", "/cover.png", Instant.EPOCH)));
        when(notificationRepository.findChapterTitles(anyCollection()))
                .thenReturn(List.of(new ChapterTitle(CHAPTER_ID, 7, "Le pont")));
        var chapter = locators.chapter(CHAPTER_ID, NOVEL_ID, 30L);

        NotificationResponse line = service.list(EMAIL, false, 0L, 0, 20).getContent().getFirst();

        assertThat(line.type()).isEqualTo(NotificationType.MENTION);
        assertThat(line.actorId()).isEqualTo(ACTOR_ID);
        assertThat(line.actorPseudo()).isEqualTo("Bob");
        assertThat(line.actorAvatarUrl()).isEqualTo("/uploads/avatars/bob.png");
        assertThat(line.novelId()).isEqualTo(NOVEL_ID);
        assertThat(line.novelTitle()).isEqualTo("Le roman");
        assertThat(line.novelCoverUrl()).isEqualTo("/cover.png");
        assertThat(line.chapterId()).isEqualTo(CHAPTER_ID);
        assertThat(line.chapterNumber()).isEqualTo(7);
        assertThat(line.chapterTitle()).isEqualTo("Le pont");
        assertThat(line.commentKind()).isEqualTo(SourceKind.CHAPTER_COMMENT);
        assertThat(line.excerpt()).isEqualTo("Bien vu");
        assertThat(line.read()).isFalse();
        assertThat(line.novelRef()).isEqualTo(locators.editionOf(CHAPTER_ID));
        assertThat(line.chapterRef()).isEqualTo(chapter);
        assertThat(locators.lookups()).isOne();
    }

    @Test
    void aGroupNamesAndCountsThePeopleWhoStillStandBehindIt() {
        bellOf(notification("Mon message"));
        when(notificationRepository.findShownActors(Set.of(NOTIFICATION_ID)))
                .thenReturn(List.of(new ShownActor(NOTIFICATION_ID, 9L, 3)));
        when(userDirectory.cardsByIds(Set.of(9L))).thenReturn(Map.of(9L, new UserCardProjection(9L, "Alice", null)));

        NotificationResponse line = service.list(EMAIL, false, 0L, 0, 20).getContent().getFirst();

        assertThat(line.actorPseudo()).isEqualTo("Alice");
        assertThat(line.eventCount()).isEqualTo(3);
    }

    @Test
    void aLineWithdrawnWhileItsPageIsReadNamesNobody() {
        bellOf(notification("Bien vu"));
        when(notificationRepository.findShownActors(anyCollection())).thenReturn(List.of());

        NotificationResponse line = service.list(EMAIL, false, 0L, 0, 20).getContent().getFirst();

        assertThat(line.actorPseudo()).isNull();
        assertThat(line.eventCount()).isZero();
    }

    @Test
    void listKeepsANotificationWhoseActorNovelAndChapterAreGone() {
        bellOf(notification("Bien vu"));
        when(userDirectory.cardsByIds(anyCollection())).thenReturn(Map.of());
        when(novelCatalog.novelsByIds(anyCollection())).thenReturn(Map.of());
        when(notificationRepository.findChapterTitles(anyCollection())).thenReturn(List.of());

        NotificationResponse line = service.list(EMAIL, false, 0L, 0, 20).getContent().getFirst();

        assertThat(line.actorId()).isNull();
        assertThat(line.actorPseudo()).isNull();
        assertThat(line.novelTitle()).isNull();
        assertThat(line.chapterTitle()).isNull();
        assertThat(line.novelRef()).isNull();
        assertThat(line.chapterRef()).isNull();
        assertThat(line.excerpt()).isEqualTo("Bien vu");
    }

    @Test
    void listWithholdsAnExcerptTheSpoilerGateKeepsClosed() {
        bellOf(notification("Le traître est le capitaine"));
        when(notificationRepository.findOpenExcerpts(eq(USER_ID), anyCollection())).thenReturn(List.of());

        NotificationResponse line = service.list(EMAIL, false, 0L, 0, 20).getContent().getFirst();

        assertThat(line.excerpt()).isNull();
        assertThat(line.commentId()).isEqualTo(5L);
    }

    @Test
    void anEmptyBellAsksForNoName() {
        bellOf();

        assertThat(service.list(EMAIL, true, null, 0, 20).getContent()).isEmpty();
        verify(userDirectory).requireIdByEmail(EMAIL);
        verifyNoInteractions(novelCatalog);
    }

    @Test
    void listClampsThePageAndItsSize() {
        bellOf();
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        service.list(EMAIL, false, -7L, -3, 500);

        verify(notificationRepository).findForUser(eq(USER_ID), eq(false), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(MAX_PAGE_SIZE);
    }

    @Test
    void listAfterASeqReadsWhatCameSinceOldestFirst() {
        when(notificationRepository.findForUserAfter(eq(USER_ID), eq(41L), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertThat(service.list(EMAIL, true, 41L, 0, 20).getContent()).isEmpty();
        verify(notificationRepository).findForUserAfter(eq(USER_ID), eq(41L), eq(true), any(Pageable.class));
    }

    @Test
    void getNamesTheActorOfANotificationOfTheUser() {
        when(notificationRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.of(notification("Bien vu")));
        when(userDirectory.cardsByIds(anyCollection()))
                .thenReturn(Map.of(ACTOR_ID, new UserCardProjection(ACTOR_ID, "Bob", null)));
        when(novelCatalog.novelsByIds(anyCollection())).thenReturn(Map.of());
        when(notificationRepository.findChapterTitles(anyCollection())).thenReturn(List.of());
        when(notificationRepository.findShownActors(anyCollection()))
                .thenReturn(List.of(new ShownActor(NOTIFICATION_ID, ACTOR_ID, 1)));

        assertThat(service.get(EMAIL, 9L).actorPseudo()).isEqualTo("Bob");
    }

    @Test
    void getOfANotificationOfAnotherUserIsNotFound() {
        when(notificationRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(EMAIL, 9L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(NotificationErrorKind.NOTIFICATION_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void findOfANotificationGoneIsEmpty() {
        when(notificationRepository.findById(9L)).thenReturn(Optional.empty());

        assertThat(service.find(9L)).isEmpty();
    }

    @Test
    void markReadMarksTheNotificationOfTheUser() {
        NotificationEntity notification = notification("Bien vu");
        when(notificationRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.of(notification));

        service.markRead(EMAIL, 9L);

        assertThat(notification.isRead()).isTrue();
        verify(events).publishEvent(new NotificationReadEvent(USER_ID));
    }

    @Test
    void aRepeatedReadProducesNoFurtherStreamOrPushSignal() {
        NotificationEntity notification = notification("Hello");
        notification.markRead();
        when(notificationRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.of(notification));

        service.markRead(EMAIL, 9L);
        service.markAllRead(EMAIL);

        assertThat(notification.isRead()).isTrue();
        verifyNoInteractions(events);
    }

    @Test
    void markingACommentReturnsTheRemainingBadgeAndAnnouncesTheChange() {
        when(notificationRepository.markCommentRead(USER_ID, SourceKind.PASSAGE_COMMENT, 8L)).thenReturn(2);
        when(notificationRepository.countByUserIdAndReadFalse(USER_ID)).thenReturn(1L);

        assertThat(service.markCommentRead(EMAIL, SourceKind.PASSAGE_COMMENT, 8L))
                .isEqualTo(new NotificationReadResponse(2, 1L));
        verify(events).publishEvent(new NotificationReadEvent(USER_ID));
    }

    @Test
    void markAllReadMarksTheWholeBellOfTheUserAndSaysSo() {
        when(notificationRepository.markAllRead(USER_ID)).thenReturn(2);

        service.markAllRead(EMAIL);

        verify(notificationRepository).markAllRead(USER_ID);
        verify(events).publishEvent(new NotificationReadEvent(USER_ID));
    }

    @Test
    void markReadOfANotificationOfAnotherUserIsNotFound() {
        when(notificationRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(EMAIL, 9L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(NotificationErrorKind.NOTIFICATION_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(events, never()).publishEvent(any(NotificationReadEvent.class));
    }

    @Test
    void unreadCountCountsTheBellOfTheUser() {
        when(notificationRepository.countByUserIdAndReadFalse(USER_ID)).thenReturn(3L);

        assertThat(service.unreadCount(EMAIL)).isEqualTo(3L);
    }

    @Test
    void theStateOfTheBellOfAUserIsItsBadgeAndItsHighestSeq() {
        when(notificationRepository.countByUserIdAndReadFalse(USER_ID)).thenReturn(3L);
        when(notificationRepository.findLatestSeq(USER_ID)).thenReturn(41L);

        assertThat(service.unreadCountOf(USER_ID)).isEqualTo(3L);
        assertThat(service.latestSeqOf(USER_ID)).isEqualTo(41L);
    }

    private void bellOf(NotificationEntity... notifications) {
        Page<NotificationEntity> page = new PageImpl<>(List.of(notifications));
        lenient().when(notificationRepository.findOpenExcerpts(eq(USER_ID), anyCollection()))
                .thenReturn(List.of(NOTIFICATION_ID));
        lenient().when(notificationRepository.findShownActors(anyCollection()))
                .thenReturn(List.of(new ShownActor(NOTIFICATION_ID, ACTOR_ID, 1)));
        when(notificationRepository.findForUser(eq(USER_ID), any(Boolean.class), any(Pageable.class)))
                .thenReturn(page);
    }

    private static NotificationEntity notification(String body) {
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, 5L, ACTOR_ID, CHAPTER_ID, null, body);
        var notification = new NotificationEntity(NotificationType.MENTION, USER_ID, NOVEL_ID, message);
        ReflectionTestUtils.setField(notification, "id", NOTIFICATION_ID);
        ReflectionTestUtils.setField(notification, "seq", NOTIFICATION_SEQ);

        return notification;
    }

    private record ShownActor(Long id, Long actorId, Integer people) implements ShownActorProjection {

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public Long getActorId() {
            return actorId;
        }

        @Override
        public Integer getPeople() {
            return people;
        }
    }

    private record ChapterTitle(Long id, Integer chapterNumber, String title) implements ChapterTitleProjection {

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public Integer getChapterNumber() {
            return chapterNumber;
        }

        @Override
        public String getTitle() {
            return title;
        }
    }
}
