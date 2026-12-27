package com.novelrealm.module.notification.social;

import java.util.List;

/** A committed inbox row can wake the phone. No private message or post content travels with it. */
public record SocialNoticeEvent(long recipientId, long id, long seq, String kind) {

    public record Publication(List<SocialNoticeEvent> notices) {}
}
