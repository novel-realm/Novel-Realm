package com.novelrealm.module.social.follow;

/** A member reported a comment or a review, in the transaction under way: it left what {@code viewer} may read. */
public record ContributionReportedEvent(long viewer) {}
