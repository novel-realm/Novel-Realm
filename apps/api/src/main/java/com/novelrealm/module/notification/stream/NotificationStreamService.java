package com.novelrealm.module.notification.stream;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.platform.stream.EventStreamService;

/**
 * The streams of the bell, one topic per user: each tab of the web site holds one while it is open. A user holds at
 * most {@link #STREAMS_PER_USER} of them, the oldest closing when another opens.
 */
@Service
class NotificationStreamService {

    static final int STREAMS_PER_USER = 5;
    static final String EVENT = "notification";

    private static final String TOPIC_PREFIX = "notifications:";

    private final EventStreamService streams;
    private final UserDirectoryService userDirectory;
    private final SocialInboxService notificationService;

    NotificationStreamService(
            EventStreamService streams,
            UserDirectoryService userDirectory,
            SocialInboxService notificationService) {
        this.streams = streams;
        this.userDirectory = userDirectory;
        this.notificationService = notificationService;
    }

    SseEmitter open(String email) {
        return streams.open(topicOf(userDirectory.requireIdByEmail(email)), STREAMS_PER_USER);
    }

    /** Tells the open streams of the user where their bell stands, read on the threads of the streams. */
    void announce(Long userId) {
        streams.publish(topicOf(userId), EVENT, () -> new NotificationStreamResponse(
                notificationService.latest(userId), notificationService.unreadCount(userId)));
    }

    void close(Long userId) {
        streams.close(topicOf(userId));
    }

    private static String topicOf(Long userId) {
        return TOPIC_PREFIX + userId;
    }
}
