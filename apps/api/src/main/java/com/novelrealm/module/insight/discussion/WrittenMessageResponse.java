package com.novelrealm.module.insight.discussion;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * A message members can read, or that a moderator hid.
 *
 * @param body       null for a post without words of its own, such as a shared quote
 * @param novelTitle null outside a novel, and among the messages of one member whose profile is private
 * @param rating     that of a review, null for the rest
 */
record WrittenMessageResponse(WrittenMessageKind kind, long id, long memberId, String pseudo, @Nullable String body,
        boolean spoiler, boolean hidden, @Nullable Long novelId, @Nullable String novelTitle, @Nullable Long chapter,
        @Nullable Integer rating, Instant writtenAt) {}
