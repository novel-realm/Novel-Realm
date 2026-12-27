package com.novelrealm.module.review;

/** Only a first rating is a publication. Withdrawal precedes the deletion of the review and any dependent rows. */
public sealed interface ReviewActivityEvent {

    record Created(long reviewId) implements ReviewActivityEvent {}

    record Withdrawn(long ownerId, long reviewId) implements ReviewActivityEvent {}

    /** Its spoiler mark covers the post that shares it, or no longer does. */
    record MarkChanged(long reviewId) implements ReviewActivityEvent {}
}
