package com.novelrealm.module.discussion.message;

import io.swagger.v3.oas.annotations.media.Schema;

/** The table a discussion message lives in. Its id is unique within that table only. */
public enum SourceKind {
    CHAPTER_COMMENT,
    PASSAGE_COMMENT,
    POST_COMMENT;

    /** Installed clients use this closed enum for chapter streams and the original bell. */
    @Schema(name = "SourceKind")
    public enum Chapter {
        CHAPTER_COMMENT,
        PASSAGE_COMMENT
    }
}
