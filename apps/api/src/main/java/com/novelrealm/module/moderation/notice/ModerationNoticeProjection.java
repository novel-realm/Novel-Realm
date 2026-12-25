package com.novelrealm.module.moderation.notice;

/** A mail to send: the words of a moderator, and the member they are for. */
record ModerationNoticeProjection(long id, String email, String pseudo, String message) {}
