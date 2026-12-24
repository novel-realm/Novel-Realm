package com.novelrealm.module.moderation.casefile;

import org.jspecify.annotations.Nullable;

/**
 * Where what was reported stands. A reply of the feed stands under its post, in the novel of that post.
 *
 * @param marked     whether the comment carries a spoiler mark, its own or that of its thread
 * @param quotePost  whether it is a post that shares a quote, which stays on the chapter of the quote
 * @param withdrawn  whether its author withdrew the post since
 * @param threadId   the comment or the post that opens the discussion, null outside one
 */
public record CasePlaceProjection(@Nullable Long novelId, @Nullable String novelTitle, @Nullable Long chapter, long chapters,
        boolean marked, boolean quotePost, boolean withdrawn, @Nullable Long threadId) {}
