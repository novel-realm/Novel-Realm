package com.novelrealm.module.passage.quotecard.print;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

@Service
public class PrintedPassageService {

    private final JdbcClient jdbc;

    public PrintedPassageService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The caller has checked the container and its veil in the same repeatable read. */
    public Passage passage(long id, boolean message) {
        String source = message ? "dm_message" : "social_post";

        return jdbc.sql("""
                SELECT q.* FROM %s s JOIN quote_print q ON q.id = s.print_id
                WHERE s.id = ? AND q.text_hash IS NOT NULL
                """.formatted(source)).param(id).query((row, index) -> {
                    var anchor = new Anchor(row.getLong("chapter_id"), row.getInt("block_index"), row.getString("text_hash"),
                            row.getString("prev_hash"), row.getString("next_hash"));
                    var end = row.getObject("end_block_index", Integer.class);

                    return new Passage(anchor, end == null ? null : new QuoteSpan(end, row.getString("quote_range_hash")));
                }).optional().orElseThrow(() -> new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));
    }

    public void requirePrint(long owner, long quoteId, @Nullable Long printId) {
        if (printId != null && !jdbc.sql("""
                SELECT EXISTS (SELECT FROM quote_print WHERE owner_id = ? AND quote_id = ? AND id = ? AND image_url IS NOT NULL)
                """).params(owner, quoteId, printId).query(Boolean.class).single()) {
            throw new ApiException(PassageErrorKind.QUOTE_PRINT_NOT_FOUND);
        }
    }

    public record Passage(Anchor anchor, @Nullable QuoteSpan span) {}
}
