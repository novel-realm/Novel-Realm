package com.novelrealm.module.catalog.edition;

import java.math.BigDecimal;

import org.jspecify.annotations.Nullable;

/**
 * A chapter an edition holds, as a report answers it.
 *
 * @param chapterNumber the ordinal of the chapter within its edition, which the server gives
 * @param sourceNumber  the number the source gives it, decimals included, null when the source gave none
 * @param address       its address at the source, as a report kept it: its key within the edition
 */
public record EditionChapterProjection(Long id, int chapterNumber, @Nullable BigDecimal sourceNumber, String address) {
}
