package com.novelrealm.module.discussion.live;

import com.novelrealm.module.discussion.message.SourceKind;

/**
 * A message of the discussion of a chapter was posted, edited or deleted, its reactions or votes changed, or an emoji
 * was put on one of its passages or removed, in the transaction under way. The readers of the chapter hear of it once
 * it is committed. No passage is named: only the app knows which of its paragraphs an anchor stands on.
 */
public record DiscussionChangedEvent(Long chapterId, SourceKind kind) {
}
