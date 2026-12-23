package com.novelrealm.module.review;

/** A reader is about to delete their review, and what they published of it with it. */
public record ReviewDeletedEvent(long ownerId, long reviewId) {
}
