package com.novelrealm.module.passage.quotecard.print;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.passage.annotation.OwnedQuoteService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.storage.ImageEncodingService.EncodedImage;

@Service
class QuotePrintService {

    private final JdbcClient jdbc;
    private final OwnedQuoteService quotes;
    private final FileStorageService files;
    private final CurrentCardService cards;

    QuotePrintService(JdbcClient jdbc, OwnedQuoteService quotes, FileStorageService files, CurrentCardService cards) {
        this.jdbc = jdbc;
        this.quotes = quotes;
        this.files = files;
        this.cards = cards;
    }

    /** Retries compare the original bytes. Only the re-encoded images reach storage. */
    record Submission(CardRecipeRequest settings, byte[] received, EncodedImage image, @Nullable EncodedImage photo) {}

    record Selection(boolean current, @Nullable String key) {}

    @Transactional
    QuotePrintResponse create(String email, long quoteId, Submission submission, Selection selection) {
        var quote = quotes.lock(email, quoteId);
        String recipe = QuotePrintValidator.recipe(submission.settings(), quote.getQuotedText());
        String fingerprint = QuotePrintValidator.fingerprint(recipe, submission.received());

        long id = jdbc.sql("SELECT id FROM quote_print WHERE quote_id = ? AND fingerprint = ?")
                .params(quoteId, fingerprint).query(Long.class).optional()
                .orElseGet(() -> store(quote, recipe, fingerprint, submission));

        if (selection.current()) {
            quotes.requireChangeable(quote.getUserId(), quoteId);
            cards.select(quote, id, selection.key(), fingerprint);
        }

        return jdbc.sql("SELECT " + QuoteCardProjection.COLUMNS + """
                FROM quote_print q LEFT JOIN quote_card live ON live.print_id = q.id WHERE q.id = ?
                """)
                .param(id).query((row, index) -> Objects.requireNonNull(QuotePrintResponse.read(row))).single();
    }

    /** A public print or Android 1.15 design photo, never the private source photo. */
    Optional<Path> sharedFile(long id, UUID token) {
        return jdbc.sql("""
                SELECT url FROM quote_print q, unnest(ARRAY[q.image_url, q.design_photo]) AS file(url)
                WHERE q.id = :id AND url IN ('/uploads/quote-prints/u' || q.owner_id || '-' || :name,
                    '/uploads/quote-cards/u' || q.owner_id || '-' || :name)
                """).param("id", id).param("name", token + ".jpg").query(String.class).optional().flatMap(files::fileOf);
    }

    private long store(PassageAnnotationEntity quote, String recipe, String fingerprint, Submission submission) {
        long owner = quote.getUserId();
        long quoteId = quote.getId();
        quotes.recordUpload(owner);

        var image = submission.image();
        String url = files.storeBytes(image.jpeg(), owner, "quote-prints", "jpg");
        String photo = submission.photo() == null ? null
                : files.storeBytes(submission.photo().jpeg(), owner, "quote-cards", "jpg");

        long id = jdbc.sql("""
                SELECT capture_quote_print(?, picture => ?, pixels => ?, settings => cast(? AS jsonb),
                    photo => ?, digest => ?)
                """).param(quoteId).param(url).param(image.height()).param(recipe).param(photo)
                .param(fingerprint).query(Long.class).single();
        completeDesigns(quoteId, id);

        return id;
    }

    // Android 1.15 could publish before its photo arrived. Complete only the matching design, once,
    // so an older post never inherits a replacement design's picture.
    private void completeDesigns(long quoteId, long id) {
        jdbc.sql("""
                UPDATE quote_print old SET image_url = fresh.image_url, width = fresh.width, height = fresh.height,
                    recipe = fresh.recipe, photo_url = fresh.photo_url
                FROM quote_print fresh, quote_card latest
                WHERE fresh.id = ? AND old.quote_id = ? AND latest.quote_id = old.quote_id AND old.image_url IS NULL
                    AND old.design = latest.design AND (old.design_photo IS NULL OR old.design_photo = latest.photo_url)
                """).params(id, quoteId).update();
    }
}
