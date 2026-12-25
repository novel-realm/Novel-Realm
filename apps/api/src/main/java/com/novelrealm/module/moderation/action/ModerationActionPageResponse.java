package com.novelrealm.module.moderation.action;

import java.util.List;

/** A page of the log, newest first. {@code total} counts the lines of every page. */
record ModerationActionPageResponse(List<ModerationActionResponse> actions, long total) {}
