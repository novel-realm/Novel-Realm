package com.novelrealm.module.notification.social;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.notification.bell.NotificationErrorKind;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
class SocialReceiptService {

    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final NotificationService bell;

    SocialReceiptService(JdbcClient jdbc, UserDirectoryService directory, NotificationService bell, ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
        this.directory = directory;
        this.bell = bell;
    }

    static boolean social(String key) {
        if (!key.startsWith("social-") && !key.startsWith("bell-")) {
            throw new ApiException(NotificationErrorKind.INVALID_NOTIFICATION_ID);
        }

        return key.startsWith("social-");
    }

    static long number(String key) {
        return CursorPageResponse.before(key.substring(social(key) ? 7 : 5));
    }

    @Transactional
    void read(InboxRequest request, String key, boolean read) {
        long viewer = lock(request);
        boolean changed = jdbc.sql((social(key) ? """
                UPDATE social_notice s SET is_read = ?, reminder = ? WHERE id = ? AND user_id = ? AND (? OR social_notice_visible(s))
                """ + request.filter() : """
                UPDATE notification SET is_read = ?, reminder = ? WHERE id = ? AND user_id = ?
                    AND (? OR (notification_listed(id, user_id, actor_id, type, comment_kind, comment_id) AND
                """ + NotificationService.COMMENT_NOT_HIDDEN + "))")
                + " RETURNING (old.is_read, old.reminder) <> (new.is_read, new.reminder)")
                .params(read, !read, number(key), viewer, read).query(Boolean.class).optional()
                .orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_UNAVAILABLE));

        if (changed) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    @Transactional
    void readGroup(InboxRequest request, List<String> keys) {
        markGroup(request, keys, "is_read = true, reminder = false", "NOT is_read");
    }

    /** Only the lines the bell still lists: another would count in the badge without a line to read. */
    @Transactional
    void unreadGroup(InboxRequest request, List<String> keys) {
        markGroup(request, keys, "is_read = false, reminder = true", "is_read");
    }

    private void markGroup(InboxRequest request, List<String> keys, String state, String differs) {
        long viewer = lock(request);
        var groups = keys.stream().collect(Collectors.partitioningBy(SocialReceiptService::social,
                Collectors.mapping(SocialReceiptService::number, Collectors.toList())));
        int changed = 0;

        for (var entry : groups.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }

            String lines = entry.getKey()
                    ? "UPDATE social_notice n SET %s WHERE user_id = :viewer AND %s AND id IN (:ids) AND social_notice_visible(n)" + request.filter()
                    : "UPDATE notification SET %s WHERE user_id = :viewer AND %s AND id IN (:ids)"
                            + " AND notification_listed(id, user_id, actor_id, type, comment_kind, comment_id) AND "
                            + NotificationService.COMMENT_NOT_HIDDEN;
            changed += jdbc.sql(lines.formatted(state, differs)).param("viewer", viewer).param("ids", entry.getValue()).update();
        }

        if (changed > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    @Transactional
    void readTarget(InboxRequest request, String kind, long id) {
        long viewer = lock(request);
        int marked = jdbc.sql("""
                UPDATE social_notice s SET is_read = true, reminder = false
                WHERE user_id = :viewer AND NOT is_read AND social_notice_visible(s)
                AND CASE :kind WHEN 'POST' THEN post_id = :id WHEN 'CONVERSATION' THEN conversation_id = :id
                    WHEN 'POST_COMMENT' THEN reply_id = :id
                    WHEN 'MEMBER' THEN follow_id IS NOT NULL AND post_id IS NULL AND review_id IS NULL AND actor_id = :id
                    WHEN 'REVIEW' THEN review_id = :id ELSE false END
                """ + request.filter()).param("viewer", viewer).param("kind", kind).param("id", id).update();

        if (marked > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    private long lock(InboxRequest request) {
        long viewer = directory.requireIdByEmail(request.email());
        bell.lockForUser(viewer);

        return viewer;
    }

    @Transactional
    void readAll(InboxRequest request) {
        long viewer = lock(request);
        int marked = bell.markAllReadOf(viewer) + jdbc.sql("""
                UPDATE social_notice s SET is_read = true, reminder = false
                WHERE user_id = ? AND NOT is_read AND social_notice_visible(s)
                """ + request.filter()).param(viewer).update();

        if (marked > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }
}
