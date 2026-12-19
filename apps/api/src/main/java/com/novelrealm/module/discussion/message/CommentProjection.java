package com.novelrealm.module.discussion.message;

import org.jspecify.annotations.Nullable;

/** The fields both discussions read from a saved comment after its source has checked access and kind. */
public interface CommentProjection {

    Long getId();

    Long getUserId();

    Long getChapterId();

    String getBody();

    boolean isDeleted();

    /** A reply always points to the root, even when it answers another reply. */
    @Nullable CommentProjection getParent();
}
