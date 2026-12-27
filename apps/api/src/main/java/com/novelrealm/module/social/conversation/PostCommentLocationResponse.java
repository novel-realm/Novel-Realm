package com.novelrealm.module.social.conversation;

import com.novelrealm.module.discussion.comment.ChapterCommentResponse;

public record PostCommentLocationResponse(long postId, long rootId, int page, int size, ChapterCommentResponse comment) {}
