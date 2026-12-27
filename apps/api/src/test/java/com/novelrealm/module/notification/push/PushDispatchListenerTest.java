package com.novelrealm.module.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.scheduling.TaskScheduler;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.bell.NotificationCreatedEvent;
import com.novelrealm.module.notification.bell.NotificationResponse;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.bell.NotificationType;
import com.novelrealm.module.notification.device.PushDeviceService;
import com.novelrealm.module.notification.read.NotificationReadEvent;

@ExtendWith(MockitoExtension.class)
class PushDispatchListenerTest {

    private static final long RECIPIENT = 1L;
    private static final long NOTIFICATION = 5L;
    private static final NovelRefResponse NOVEL_REF =
            new NovelRefResponse(3L, 30L, "royalroad", "/fiction/30", "en", "Le roman", null);
    private static final ChapterRefResponse CHAPTER_REF =
            new ChapterRefResponse(4L, "/fiction/30/chapter/4", new BigDecimal("7.5"), 7, "Le pont");
    private static final NotificationCreatedEvent REPLY =
            new NotificationCreatedEvent(NOTIFICATION, RECIPIENT, NotificationType.COMMENT_REPLY);

    @Mock
    private NotificationService notificationService;

    @Mock
    private PushDeviceService deviceService;

    private final List<PushRequest> sent = new ArrayList<>();
    private PushStatus answer = PushStatus.SENT;
    @Mock
    private TaskScheduler scheduler;
    private PushDispatchListener listener;

    @BeforeEach
    void setUp() {
        PushPort port = request -> {
            sent.add(request);

            return answer;
        };

        listener = new PushDispatchListener(notificationService, deviceService, port, Runnable::run, scheduler);
    }

    private List<Runnable> captureRetries() {
        var pending = new ArrayList<Runnable>();
        when(scheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            pending.add(call.getArgument(0, Runnable.class));

            return null;
        });

        return pending;
    }

    @Test
    void transientFailuresRetryOnlyTheFailedDeviceAndRecheckEligibility() {
        var pending = captureRetries();

        var request = new PushRequest("device", Map.of("type", "MENTION"), true, null);
        answer = PushStatus.TRANSIENT;
        listener.send(request, () -> true);
        listener.send(request, () -> false);
        answer = PushStatus.SENT;
        pending.forEach(Runnable::run);

        assertThat(pending).hasSize(2);
        assertThat(sent).containsExactly(request, request, request);
    }

    @Test
    void queuedRetriesAreBoundedAndReleaseCapacityWhenTheyRun() {
        var pending = captureRetries();

        var request = new PushRequest("device", Map.of("type", "MENTION"), true, null);
        answer = PushStatus.TRANSIENT;

        for (int i = 0; i <= PushConfig.QUEUED_PUSHES; i++) {
            listener.send(request, () -> false);
        }

        assertThat(pending).hasSize(PushConfig.QUEUED_PUSHES);

        pending.removeFirst().run();
        listener.send(request, () -> false);

        assertThat(pending).hasSize(PushConfig.QUEUED_PUSHES);
    }

    @Test
    void aReplyRingsEachDeviceOfTheRecipientAtOnce() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a", "b"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));

        listener.onCreated(REPLY);

        assertThat(sent).extracting(PushRequest::token).containsExactly("a", "b");
        assertThat(sent).allSatisfy(request -> {
            assertThat(request.urgent()).isTrue();
            assertThat(request.collapseKey()).isNull();
        });
    }

    @Test
    void thePushNamesTheActorAndTheNovelButNeverCarriesTheMessage() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));

        listener.onCreated(REPLY);

        assertThat(sent.getFirst().data())
                .containsEntry("recipientId", "1")
                .containsEntry("notificationId", "5")
                .containsEntry("seq", "41")
                .containsEntry("type", "COMMENT_REPLY")
                .containsEntry("actorPseudo", "Bob")
                .containsEntry("novelTitle", "Le roman")
                .containsEntry("chapterId", "4")
                .containsEntry("commentKind", "PASSAGE_COMMENT")
                .containsEntry("eventCount", "1")
                .doesNotContainKey("excerpt")
                .doesNotContainValue("Bien vu")
                .doesNotContainKey("novelCoverUrl");
    }

    @Test
    void aMarkBeforeRetryStopsThePushWithTheEarlierChapterTitle() {
        var open = notification(NotificationType.COMMENT_REPLY);
        var closed = new NotificationResponse(NOTIFICATION, 41L, NotificationType.COMMENT_REPLY, 2L, "Bob",
                null, 3L, "Le roman", "/cover.png", 4L, 7, null, SourceKind.PASSAGE_COMMENT, 9L, 12, null,
                1, false, Instant.EPOCH, NOVEL_REF, CHAPTER_REF.untitled(), false);
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(open)).thenReturn(Optional.of(closed));

        var pending = captureRetries();
        answer = PushStatus.TRANSIENT;
        listener.onCreated(REPLY);
        answer = PushStatus.SENT;
        pending.getFirst().run();

        assertThat(sent).hasSize(1);
        assertThat(PushRequest.dataOf(RECIPIENT, closed).get("chapterRef")).doesNotContain("Le pont");
    }

    @Test
    void thePushLocatesTheNovelAndTheChapterAsTheBellDoes() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));

        listener.onCreated(REPLY);

        Map<String, String> data = sent.getFirst().data();
        assertThat(JsonMapper.shared().readValue(data.get("novelRef"), NovelRefResponse.class)).isEqualTo(NOVEL_REF);
        assertThat(JsonMapper.shared().readValue(data.get("chapterRef"), ChapterRefResponse.class)).isEqualTo(CHAPTER_REF);
    }

    @Test
    void reactionsWaitForTheDeviceToBeAwakeAndCollapseOnlyWithinTheirGroup() {
        when(deviceService.tokensShowing(RECIPIENT, "REACTION")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.REACTION)));

        listener.onCreated(new NotificationCreatedEvent(NOTIFICATION, RECIPIENT, NotificationType.REACTION));

        assertThat(sent).singleElement().satisfies(request -> {
            assertThat(request.urgent()).isFalse();
            assertThat(request.collapseKey()).isEqualTo("reaction-5");
            assertThat(request.data()).containsEntry("type", "REACTION");
        });
    }

    @Test
    void oneDeviceThatFailsNeverKeepsTheOthersFromRinging() {
        answer = PushStatus.TOKEN_GONE;
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a", "b"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));
        doThrow(new IllegalStateException("database down")).when(deviceService).forget("a");

        listener.onCreated(REPLY);

        assertThat(sent).extracting(PushRequest::token).containsExactly("a", "b");
        verify(deviceService).forget("b");
    }

    @Test
    void aDispatchThatFailsIsLoggedAndDropped() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY"))
                .thenThrow(new IllegalStateException("database down"));

        assertThatNoException().isThrownBy(() -> listener.onCreated(REPLY));
        assertThat(sent).isEmpty();
    }

    @Test
    void aRecipientWithoutADeviceCostsNoReading() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of());

        listener.onCreated(REPLY);

        verifyNoInteractions(notificationService);
        assertThat(sent).isEmpty();
    }

    @Test
    void aQueuedPushSkipsANotificationReadBeforeDispatch() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY, true)));

        listener.onCreated(REPLY);

        assertThat(sent).isEmpty();
    }

    @Test
    void aQueuedPushSkipsANotificationWhoseSenderHasLeft() {
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION))
                .thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY, false, true)));

        listener.onCreated(REPLY);

        assertThat(sent).isEmpty();
    }

    @Test
    void aTokenFcmNoLongerKnowsIsForgotten() {
        answer = PushStatus.TOKEN_GONE;
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("dead"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));

        listener.onCreated(REPLY);

        verify(deviceService).forget("dead");
    }

    @Test
    void aFailedPushKeepsTheDevice() {
        answer = PushStatus.FAILED;
        when(deviceService.tokensShowing(RECIPIENT, "COMMENT_REPLY")).thenReturn(List.of("a"));
        when(notificationService.find(NOTIFICATION)).thenReturn(Optional.of(notification(NotificationType.COMMENT_REPLY)));

        listener.onCreated(REPLY);

        verify(deviceService, never()).forget(any());
    }

    @Test
    void aBurstOfReadsMakesOneSilentCollapsibleSignalForAllTheRecipientsDevices() {
        var pending = new ArrayList<Runnable>();
        when(scheduler.getClock()).thenReturn(Clock.systemUTC());
        when(scheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            pending.add(call.getArgument(0, Runnable.class));

            return null;
        });

        when(deviceService.tokensOf(RECIPIENT)).thenReturn(List.of("a", "b"));

        for (int request = 0; request < 50; request++) {
            listener.onRead(new NotificationReadEvent(RECIPIENT));
        }

        assertThat(sent).isEmpty();
        List.copyOf(pending).forEach(Runnable::run);

        assertThat(sent).extracting(PushRequest::token).containsExactly("a", "b");
        assertThat(sent).allSatisfy(request -> {
            assertThat(request.urgent()).isFalse();
            assertThat(request.data()).containsExactlyInAnyOrderEntriesOf(
                    Map.of("sync", "notification-read", "recipientId", "1"));
            assertThat(request.collapseKey()).isEqualTo("notification-read");
        });

        listener.onRead(new NotificationReadEvent(RECIPIENT));
        assertThat(pending).hasSize(2);
    }

    private static NotificationResponse notification(NotificationType type) {
        return notification(type, false);
    }

    private static NotificationResponse notification(NotificationType type, boolean read) {
        return notification(type, read, false);
    }

    private static NotificationResponse notification(NotificationType type, boolean read, boolean deleted) {
        return new NotificationResponse(NOTIFICATION, 41L, type, deleted ? null : 2L, deleted ? "Deleted account" : "Bob",
                null, 3L, "Le roman", "/cover.png", 4L, 7, "Le pont", SourceKind.PASSAGE_COMMENT, 9L, 12, "Bien vu",
                1, read, Instant.EPOCH, NOVEL_REF, CHAPTER_REF, deleted);
    }
}
