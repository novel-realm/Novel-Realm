package com.novelrealm.module.moderation.casefile;

/** What a moderator can decide about a report. {@code WARN} only tells the member, with or without a suspension. */
public enum ModerationMoveKind { DISMISS, WARN, MARK_SPOILER, HIDE, HIDE_UNTIL_CHAPTER, CLEAR_PROFILE }
