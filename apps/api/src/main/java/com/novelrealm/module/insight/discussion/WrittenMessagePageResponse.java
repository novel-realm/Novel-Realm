package com.novelrealm.module.insight.discussion;

import java.util.List;

/** A page of messages, newest first. {@code total} counts those of every page. */
record WrittenMessagePageResponse(List<WrittenMessageResponse> messages, long total) {}
