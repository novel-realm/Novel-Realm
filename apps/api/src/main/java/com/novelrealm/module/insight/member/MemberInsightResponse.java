package com.novelrealm.module.insight.member;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A member, with their reading of the period.
 *
 * @param opened         whether they ever opened a chapter
 * @param recentDays     the reading time of each of the last 28 days, oldest first, whatever the period
 * @param libraryNovels  the novels they keep today
 * @param lastNovelTitle the novel they last read, null when they read none or their profile is private
 * @param lastSource     where they last read
 * @param messages       what they wrote in the period
 * @param appVersion     the version of the app their last phone runs, null when it never said
 */
record MemberInsightResponse(long id, String pseudo, MemberActivityStatus status, Instant joinedAt, Instant lastSeenAt,
        boolean opened, List<Long> recentDays, long readingDays, long readingTimeMs, long finishedChapters,
        long libraryNovels, @Nullable String lastNovelTitle, boolean privateProfile, @Nullable String lastSource,
        long messages, @Nullable String appVersion) {}
