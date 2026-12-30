package com.novelrealm.module.passage.quotecard.print;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;

@Service
public class CurrentCardService {

    private final JdbcClient jdbc;
    private final CreationReceiptService receipts;
    private final QuotePrintCleanupService cleanup;

    CurrentCardService(JdbcClient jdbc, CreationReceiptService receipts, QuotePrintCleanupService cleanup) {
        this.jdbc = jdbc;
        this.receipts = receipts;
        this.cleanup = cleanup;
    }

    public Map<Long, QuoteCardProjection> cards(Collection<Long> quoteIds) {
        if (quoteIds.isEmpty()) {
            return Map.of();
        }

        return jdbc.sql("SELECT live.quote_id, " + QuoteCardProjection.COLUMNS + """
                FROM quote_card live JOIN quote_print q ON q.id = live.print_id WHERE live.quote_id IN (:ids)
                """).param("ids", quoteIds).query((row, index) -> Map.entry(row.getLong("quote_id"), QuoteCardProjection.read(row)))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** A retry can find the same picture after another phone has selected a different one. */
    void select(PassageAnnotationEntity quote, long id, @Nullable String key, String fingerprint) {
        var save = new Submission(quote.getUserId(), Operation.CARD_SAVE, key, quote.getId(), fingerprint);

        receipts.once(save, () -> select(quote.getId(), id), previous -> previous, Long::longValue);
        cleanup.prune(quote.getUserId());
    }

    private long select(long quoteId, long id) {
        jdbc.sql("""
                INSERT INTO quote_card (quote_id, print_id) VALUES (?, ?)
                ON CONFLICT (quote_id) DO UPDATE SET print_id = excluded.print_id, design = NULL,
                    photo_url = NULL, updated_at = clock_timestamp()
                WHERE quote_card.print_id <> excluded.print_id
                """).params(quoteId, id).update();

        return id;
    }
}
