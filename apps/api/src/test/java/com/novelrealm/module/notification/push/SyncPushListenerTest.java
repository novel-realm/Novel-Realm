package com.novelrealm.module.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.device.PushDeviceService;
import com.novelrealm.module.sync.change.SyncChangedEvent;

class SyncPushListenerTest {

    private static final long MEMBER = 3L;
    private static final UUID PHONE = UUID.fromString("00000000-0000-4000-8000-00000000000a");
    private static final UUID TABLET = UUID.fromString("00000000-0000-4000-8000-00000000000b");
    private static final Instant START = Instant.parse("2026-12-15T10:00:00Z");

    private final PushDeviceService devices = mock(PushDeviceService.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final List<PushRequest> sent = new ArrayList<>();
    private final List<Scheduled> scheduled = new ArrayList<>();
    private Instant now = START;
    private SyncPushListener listener;

    @BeforeEach
    void setUp() {
        PushDispatchListener dispatcher = new PushDispatchListener(mock(NotificationService.class), devices,
                request -> {
                    sent.add(request);

                    return PushStatus.SENT;
                }, Runnable::run, org.mockito.Mockito.mock(org.springframework.scheduling.TaskScheduler.class));
        when(scheduler.getClock()).thenAnswer(call -> Clock.fixed(now, ZoneOffset.UTC));
        when(scheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            scheduled.add(new Scheduled(call.getArgument(0), call.getArgument(1)));

            return null;
        });

        when(devices.tokensExcept(MEMBER, PHONE)).thenReturn(List.of("tablet-token"));
        when(devices.tokensOf(MEMBER)).thenReturn(List.of("phone-token", "tablet-token"));
        listener = new SyncPushListener(devices, dispatcher, scheduler);
    }

    @Test
    void aSyncRingsTheOtherDevicesAtOnceWithASilentMessage() {
        listener.changed(new SyncChangedEvent(MEMBER, PHONE));
        runDue();

        assertThat(sent).singleElement().satisfies(request -> {
            assertThat(request.token()).isEqualTo("tablet-token");
            assertThat(request.data()).isEqualTo(Map.of("recipientId", "3", "sync", SyncPushListener.READING));
            assertThat(request.urgent()).isFalse();
            assertThat(request.collapseKey()).isEqualTo(SyncPushListener.READING_SYNC);
        });
    }

    @Test
    void theSyncsOfTheNextThirtySecondsGoTogetherAtItsEnd() {
        listener.changed(new SyncChangedEvent(MEMBER, PHONE));
        runDue();
        now = START.plusSeconds(5);

        listener.changed(new SyncChangedEvent(MEMBER, PHONE));
        listener.changed(new SyncChangedEvent(MEMBER, TABLET));

        assertThat(scheduled).singleElement()
                .satisfies(next -> assertThat(next.at()).isEqualTo(START.plus(SyncPushListener.THROTTLE)));

        runDue();

        assertThat(sent).extracting(PushRequest::token)
                .containsExactly("tablet-token", "phone-token", "tablet-token");
    }

    private void runDue() {
        List<Scheduled> due = List.copyOf(scheduled);
        scheduled.clear();
        due.forEach(task -> task.task().run());
    }

    private record Scheduled(Runnable task, Instant at) {}
}
