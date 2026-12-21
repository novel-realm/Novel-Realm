package com.novelrealm.module.notification.push;

import java.util.Map;

import org.jspecify.annotations.Nullable;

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
            case "DIRECT_MESSAGE", "DM_REQUEST", "COMMENT_REPLY", "POST_REPLY", "MENTION" -> true;
            default -> false;
        };

        String group = switch (kind) {
            case "REACTION" -> "reaction-" + groupId;
            case "POST_LIKE" -> "post-like-" + groupId;
            default -> null;
        };

        return new PushRequest(token, data, urgent, group);
    }
}
