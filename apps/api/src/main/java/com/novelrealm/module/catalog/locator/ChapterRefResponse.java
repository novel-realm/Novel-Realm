package com.novelrealm.module.catalog.locator;

import java.math.BigDecimal;

import org.jspecify.annotations.Nullable;

/**
 * Where a chapter is read, within the edition of the {@link NovelRefResponse} beside it.
 *
 * @param address the address of the chapter at the source, relative to its site: its key within the edition
 * @param number  the number the source gives it, decimals included, null when it gives none
 * @param ordinal its place in the edition, which the server gives and the spoiler gate compares
 * @param title   its title at the source, empty when it has none or when the response veils it
 */
public record ChapterRefResponse(
        long chapterId, String address, @Nullable BigDecimal number, int ordinal, String title) {

    /** Keep the current address and position when showing the chapter as it appeared on a quote. */
    public ChapterRefResponse printed(@Nullable BigDecimal sourceNumber, @Nullable String heading) {
        return new ChapterRefResponse(chapterId, address, sourceNumber, ordinal, heading == null ? "" : heading);
    }

    /** The chapter without its title, which may give away what happens there, for a viewer who has not read it. */
    public ChapterRefResponse untitled() {
        return new ChapterRefResponse(chapterId, address, number, ordinal, "");
    }
}
