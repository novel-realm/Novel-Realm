package com.novelrealm.module.passage.quotecard.android115;

import java.text.BreakIterator;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardLayer;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardLayerPlacement;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardRange;
import com.novelrealm.platform.web.ApiException;

/**
 * What a design must respect of its quote, beyond the limits of each field: the passage kept lies in the quote, the
 * rewrite stays within what a card can print, and the underlined words lie in the text the card shows, apart.
 */
final class QuoteCardValidator {

    private QuoteCardValidator() {}

    /** @throws ApiException when the design does not fit the quote */
    static void check(QuoteCardRequest design, String quoted) {
        CardRange kept = design.kept();

        if (kept != null && !inside(kept, quoted.length())) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_INVALID_PASSAGE);
        }

        if (design.rewrite() != null && graphemes(design.rewrite()) > QuoteCardRequest.MAX_REWRITE_GRAPHEMES) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_LONG_REWRITE);
        }

        // The request turns a missing list into an empty one.
        if (!apart(Objects.requireNonNull(design.marks()), shown(design, quoted))) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_TOO_MANY_MARKS);
        }

        if (!distinct(Objects.requireNonNull(design.layout()))) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_INVALID_LAYOUT);
        }
    }

    /**
     * The range the marks may cover: the whole rewrite when there is one, else the passage kept, else the whole quote.
     * Marks count in the original quote unless the card is rewritten.
     */
    private static CardRange shown(QuoteCardRequest design, String quoted) {
        if (design.rewrite() != null) {
            return new CardRange(0, design.rewrite().length());
        }

        return design.kept() == null ? new CardRange(0, quoted.length()) : design.kept();
    }

    private static boolean apart(List<CardRange> marks, CardRange shown) {
        List<CardRange> ordered = marks.stream().sorted(Comparator.comparingInt(CardRange::start)).toList();
        int reached = shown.start();

        for (CardRange mark : ordered) {
            if (mark.start() < reached || mark.end() <= mark.start() || mark.end() > shown.end()) {
                return false;
            }

            reached = mark.end();
        }

        return true;
    }

    private static boolean distinct(List<CardLayerPlacement> layout) {
        Set<CardLayer> seen = new HashSet<>();

        return layout.stream().allMatch(placement -> seen.add(placement.layer()));
    }

    private static boolean inside(CardRange range, int length) {
        return range.start() >= 0 && range.start() < range.end() && range.end() <= length;
    }

    static int graphemes(@Nullable String text) {
        if (text == null) {
            return 0;
        }

        BreakIterator characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(text);
        int count = 0;

        while (characters.next() != BreakIterator.DONE) {
            count++;
        }

        return count;
    }
}
