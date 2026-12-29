package com.novelrealm.module.notification.push;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.notification.bell.NotificationResponse;

/**
 * A data message for one device. The app shows it itself, from {@code data}, so that it reads the same in the
 * foreground and in the background.
 *
 * @param token       the FCM registration token of the device
 * @param data        the fields of the notification, as strings
 * @param urgent      whether FCM wakes the device at once (a reply), or may wait for it to be awake (new chapters)
 * @param collapseKey the category whose messages FCM keeps only the latest of while offline, null for independent deliveries
 */
record PushRequest(String token, Map<String, String> data, boolean urgent, @Nullable String collapseKey) {

    static PushRequest visible(String token, Map<String, String> data, String kind, long groupId) {
        boolean urgent = switch (kind) {
            case "DIRECT_MESSAGE", "DM_REQUEST", "COMMENT_REPLY", "POST_REPLY", "MENTION", "POST_MENTION",
                    "POST_COMMENT_REPLY", "POST_COMMENT_MENTION" -> true;
            default -> false;
        };

        String group = switch (kind) {
            case "REACTION" -> "reaction-" + groupId;
            case "POST_LIKE" -> "post-like-" + groupId;
            case "POST_COMMENT_REACTION" -> "post-comment-reaction-" + groupId;
            default -> null;
        };

        return new PushRequest(token, data, urgent, group);
    }

    static Map<String, String> dataOf(Long recipientId, NotificationResponse notification) {
        Map<String, String> data = new HashMap<>();
        data.put("recipientId", recipientId.toString());
        data.put("notificationId", notification.id().toString());
        data.put("seq", notification.seq().toString());
        data.put("type", notification.type().name());
        putIfPresent(data, "actorPseudo", notification.actorPseudo());
        putIfPresent(data, "novelId", notification.novelId());
        putIfPresent(data, "novelTitle", notification.novelTitle());
        putIfPresent(data, "chapterId", notification.chapterId());
        putIfPresent(data, "chapterNumber", notification.chapterNumber());
        putIfPresent(data, "commentKind", notification.commentKind());
        putIfPresent(data, "commentId", notification.commentId());
        putIfPresent(data, "blockIndex", notification.blockIndex());
        data.put("eventCount", Integer.toString(notification.eventCount()));
        putIfPresent(data, "novelRef", json(notification.novelRef()));
        putIfPresent(data, "chapterRef", json(notification.chapterRef()));

        return data;
    }

    private static @Nullable String json(@Nullable Object locator) {
        return locator == null ? null : JsonMapper.shared().writeValueAsString(locator);
    }

    private static void putIfPresent(Map<String, String> data, String key, @Nullable Object value) {
        if (value != null) {
            data.put(key, value.toString());
        }
    }
}
