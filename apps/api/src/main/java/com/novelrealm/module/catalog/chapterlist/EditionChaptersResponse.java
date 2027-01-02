package com.novelrealm.module.catalog.chapterlist;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The chapters an edition holds past the chapter the app named, in the order of their ordinals. An answer stops after
 * {@link EditionChapterListService#CHAPTERS_PER_ANSWER} chapters of all its editions, those of the lowest ids of each:
 * {@code more} then says the edition may hold others, which a read after the highest id among these gives, or after
 * the chapter the app named when the answer gave none.
 */
public record EditionChaptersResponse(long editionId, List<EditionChapterResponse> chapters, boolean more) {

    /**
     * A chapter as the source lists it, under the id the comments, quotes and posts know it by.
     *
     * @param address     its address at the source, as a report kept it: its key within the edition
     * @param name        its title at the source, empty when it has none
     * @param number      the number the source gives it, decimals included, null when it gives none
     * @param ordinal     its place in the edition, which the server gives
     * @param publishedAt when the source published it, null when it does not say
     * @param reportedAt  when a member first reported it
     */
    public record EditionChapterResponse(long id, String address, String name, @Nullable BigDecimal number,
            int ordinal, @Nullable Instant publishedAt, Instant reportedAt) {}
}
