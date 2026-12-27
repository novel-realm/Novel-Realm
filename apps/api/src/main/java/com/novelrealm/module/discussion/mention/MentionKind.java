package com.novelrealm.module.discussion.mention;

import com.novelrealm.module.discussion.message.SourceKind;

/** A post can carry mentions without becoming a source of comment votes or reactions. */
enum MentionKind {
    CHAPTER_COMMENT, PASSAGE_COMMENT, POST_COMMENT, POST;

    static MentionKind from(SourceKind source) {
        return switch (source) {
            case CHAPTER_COMMENT -> CHAPTER_COMMENT;
            case PASSAGE_COMMENT -> PASSAGE_COMMENT;
            case POST_COMMENT -> POST_COMMENT;
        };
    }
}
