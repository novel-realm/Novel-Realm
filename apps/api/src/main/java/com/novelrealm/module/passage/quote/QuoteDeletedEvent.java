package com.novelrealm.module.passage.quote;

/** A reader is about to delete a quote they keep, and what they published of it with it. */
public record QuoteDeletedEvent(long ownerId, long quoteId) {
}
