package com.novelrealm.module.messaging.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.platform.stream.EventStreamService;

class MessagingStreamServiceTest {

    private static final long CHAT = 11;
    private static final long VIEWER = 7;
    private static final long PEER = 8;
    private static final long MESSAGE = 42;

    private final List<Object> published = new ArrayList<>();
    private final MessagingStreamService stream = new MessagingStreamService(mock(EventStreamService.class), published::add,
            mock(MessagingAccessService.class));

    @Test
    void aChangeInAnOpenConversationReachesBothMembersAndThePeersAlerts() {
        change(false);

        assertThat(published).containsExactly(updated(VIEWER), updated(PEER), new DirectAlertEvent(PEER));
    }

    @Test
    void aChangeInAClosedConversationReachesTheViewerAlone() {
        change(true);

        assertThat(published).containsExactly(updated(VIEWER));
    }

    private void change(boolean closed) {
        var context = new ConversationAccessProjection(CHAT, VIEWER, PEER, PEER, "ACTIVE", "ACTIVE", closed, closed);

        stream.changed(context, MESSAGE, EventKind.UPDATED, true);
        stream.refreshPeerAlerts(context);
    }

    private static MessagingEvent updated(long recipient) {
        return new MessagingEvent(recipient, CHAT, MESSAGE, EventKind.UPDATED, null);
    }
}
