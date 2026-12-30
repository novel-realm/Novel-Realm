package com.novelrealm.module.passage.anchor;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.passage.annotation.OwnedQuoteService;
import com.novelrealm.module.passage.quotecard.print.PrintedPassageService;
import com.novelrealm.module.passage.quotecard.print.PrintedPassageService.Passage;

@Service
@Transactional(readOnly = true)
public class QuoteAnchorService {

    private final OwnedQuoteService quotes;
    private final PrintedPassageService prints;
    private final ChapterLookupService chapters;
    private final LocatorService locators;

    public QuoteAnchorService(OwnedQuoteService quotes, PrintedPassageService prints, ChapterLookupService chapters,
            LocatorService locators) {
        this.quotes = quotes;
        this.prints = prints;
        this.chapters = chapters;
        this.locators = locators;
    }

    public QuoteAnchorResponse resolveAnchor(String email, long quoteId) {
        var quote = quotes.own(email, quoteId);

        return anchor(new Passage(quote.anchor(), quote.getQuoteSpan()), true);
    }

    public QuoteAnchorResponse postAnchor(long post, boolean showTitle) {
        return anchor(prints.passage(post, false), showTitle);
    }

    public QuoteAnchorResponse messageAnchor(long message, boolean showTitle) {
        return anchor(prints.passage(message, true), showTitle);
    }

    public QuoteShareProjection forSharing(long sender, long quoteId, @Nullable Long printId) {
        var quote = quotes.own(sender, quoteId);
        prints.requirePrint(sender, quoteId, printId);

        return new QuoteShareProjection(quote.getChapterId(), quote.anchor().blockIndex(), quote.getQuotedText());
    }

    public record QuoteShareProjection(long chapterId, int blockIndex, String text) {}

    private QuoteAnchorResponse anchor(Passage quote, boolean showTitle) {
        ChapterResponse chapter = chapters.requireChapter(quote.anchor().chapterId());

        return QuoteAnchorResponse.of(chapter, quote,
                locators.locate(List.of(chapter), ChapterResponse::novelId, ChapterResponse::id), showTitle);
    }
}
