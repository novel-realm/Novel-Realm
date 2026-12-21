package com.novelrealm.module.notification.stream;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.platform.stream.EventStreamService;

/** The bell is a permanent subscription of a device and the only one of a legacy browser stream. */
@Service
class NotificationStreamService {

    static final String EVENT = "notification";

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
        long user = userDirectory.requireIdByEmail(email);

        return streams.openMember(user, null, EventStreamService.bell(user));
    }

    /** Tells the open streams of the user where their bell stands, read on the threads of the streams. */
    void announce(Long userId) {
        streams.publish(EventStreamService.bell(userId), EVENT, () -> new NotificationStreamResponse(
                notificationService.latest(userId), notificationService.unreadCount(userId)));
    }

    void close(Long userId) {
        streams.closeMember(userId);
    }
}
