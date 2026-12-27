package com.novelrealm.module.discussion.message;

import org.jspecify.annotations.Nullable;

/** The identity used to load a whole page of feedback, independently of its location. */
public interface CommentProjection {

    Long getId();

    Long getUserId();

    interface InChapter extends CommentProjection {

        Long getChapterId();

        String getBody();

        boolean isDeleted();

        /** A reply always points to the root, even when it answers another reply. */
        @Nullable InChapter getParent();
    }
}
