package com.novelrealm.module.notification.push;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.scheduling.TaskScheduler;

import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.device.PushDeviceService;
import com.novelrealm.module.social.follow.MemberRestrictionEvent;

class DirectMessagePushListenerTest {

    private final MessagingPushService messages = mock(MessagingPushService.class);
    private final PushDeviceService devices = mock(PushDeviceService.class);
    private final List<PushRequest> sent = new ArrayList<>();
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final PushDispatchListener dispatcher = new PushDispatchListener(mock(NotificationService.class), devices,
            request -> {
                sent.add(request);

                return PushStatus.SENT;
            }, Runnable::run, scheduler);
    private final DirectMessagePushListener listener = new DirectMessagePushListener(messages, dispatcher);
    private final DirectPushEvent event = new DirectPushEvent(7, 11, 42);

    @Test
    void sendsOnlyTheAuthorizedPreviewToEnabledDevices() {
        var payload = Map.of("payloadType", "DIRECT_MESSAGE", "conversationId", "11", "groupKey", "dm:11", "preview", "Nouveau message");
        when(devices.tokensShowing(7, "DIRECT_MESSAGE")).thenReturn(List.of("test-token"));
        when(messages.payload(event)).thenReturn(Optional.of(payload));

        listener.message(event);

        assertThat(sent).containsExactly(new PushRequest("test-token", payload, true, null));
    }

    @Test
    void requestsUseTheirOwnChannelThroughTheSameDispatcher() {
        var payload = Map.of("payloadType", "DIRECT_MESSAGE", "previewKind", "REQUEST");
        when(devices.tokensShowing(7, "DM_REQUEST")).thenReturn(List.of("requests"));
        when(messages.payload(event)).thenReturn(Optional.of(payload));

        listener.message(event);

        assertThat(sent).containsExactly(new PushRequest("requests", payload, true, null));
    }

    @Test
    void mutedReadOrBlockedMessagesNeverReachTheFcmAdapter() {
        when(devices.tokensShowing(7, "DIRECT_MESSAGE")).thenReturn(List.of("test-token"));
        when(messages.payload(event)).thenReturn(Optional.empty());

        listener.message(event);

        assertThat(sent).isEmpty();
    }

    @Test
    void aBlockRefreshesBothMembersAndRepeatedReadsShareOneSilentRefresh() {
        var pending = new ArrayList<Runnable>();
        when(scheduler.getClock()).thenReturn(Clock.systemUTC());
        when(scheduler.schedule(ArgumentMatchers.any(Runnable.class), ArgumentMatchers.any(Instant.class))).thenAnswer(call -> {
            pending.add(call.getArgument(0, Runnable.class));

            return null;
        });

        when(devices.tokensOf(7L)).thenReturn(List.of("first", "second"));
        when(devices.tokensOf(8L)).thenReturn(List.of("other"));

        listener.restricted(new MemberRestrictionEvent(7, 8, true));
        listener.restricted(new MemberRestrictionEvent(9, 8, false));
        listener.changed(new DirectAlertEvent(7));
        listener.changed(new DirectAlertEvent(7));
        pending.forEach(Runnable::run);

        assertThat(sent).containsExactlyInAnyOrder(refresh("first", "7"), refresh("second", "7"), refresh("other", "8"));
    }

    private PushRequest refresh(String token, String recipient) {
        return new PushRequest(token, Map.of("recipientId", recipient, "sync", "direct-messages"), false, "direct-messages");
    }
}
