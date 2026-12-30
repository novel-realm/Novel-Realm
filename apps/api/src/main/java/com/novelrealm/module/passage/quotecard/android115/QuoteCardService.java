package com.novelrealm.module.passage.quotecard.android115;

import java.util.Objects;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.passage.annotation.OwnedQuoteService;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardPictureSource;
import com.novelrealm.module.passage.quotecard.print.QuotePrintCleanupService;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.storage.ImageEncodingService.EncodedImage;
import com.novelrealm.platform.web.ApiException;

/** Android 1.15 sends a schema 2 design and its photo in separate requests. */
@Service
@Transactional
class QuoteCardService {

    private final JdbcClient jdbc;
    private final OwnedQuoteService quotes;
    private final FileStorageService storage;
    private final QuotePrintCleanupService cleanup;

    QuoteCardService(JdbcClient jdbc, OwnedQuoteService quotes, FileStorageService storage, QuotePrintCleanupService cleanup) {
        this.jdbc = jdbc;
        this.quotes = quotes;
        this.storage = storage;
        this.cleanup = cleanup;
    }

    QuoteCardResponse save(String email, long quoteId, QuoteCardRequest design) {
        var quote = quotes.lock(email, quoteId);
        QuoteCardValidator.check(design, quote.getQuotedText());
        quotes.requireChangeable(quote.getUserId(), quoteId);

        String json = QuoteCardResponse.JSON.writeValueAsString(design);
        int changed = jdbc.sql("""
                UPDATE quote_card SET design = ?, photo_url = CASE WHEN ? THEN photo_url END, updated_at = clock_timestamp()
                WHERE quote_id = ?
                """).params(json, design.picture().source() == CardPictureSource.PHOTO, quoteId).update();

        if (changed == 0) {
            jdbc.sql("INSERT INTO quote_card (quote_id, design) VALUES (?, ?)").params(quoteId, json).update();
        }

        return saved(quote.getUserId(), quoteId);
    }

    QuoteCardResponse savePhoto(String email, long quoteId, EncodedImage photo) {
        long owner = quotes.lock(email, quoteId).getUserId();
        quotes.requireChangeable(owner, quoteId);

        if (!jdbc.sql("SELECT EXISTS (SELECT FROM quote_card WHERE quote_id = ? AND design IS NOT NULL)")
                .param(quoteId).query(Boolean.class).single()) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_PHOTO_FIRST);
        }

        quotes.recordUpload(owner);
        String url = storage.storeBytes(photo.jpeg(), owner, "quote-cards", "jpg");
        jdbc.sql("UPDATE quote_card SET photo_url = ?, updated_at = clock_timestamp() WHERE quote_id = ?")
                .params(url, quoteId).update();

        return saved(owner, quoteId);
    }

    private QuoteCardResponse saved(long owner, long quoteId) {
        cleanup.prune(owner);

        return jdbc.sql("SELECT design, photo_url, updated_at FROM quote_card WHERE quote_id = ?")
                .param(quoteId).query((row, index) -> Objects.requireNonNull(QuoteCardResponse.read(
                        row.getString("design"), row.getString("photo_url"), row.getTimestamp("updated_at").toInstant())))
                .single();
    }
}
