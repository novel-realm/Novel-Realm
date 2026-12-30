package com.novelrealm.module.passage.quotecard.android115;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** The design of a card, the photo it draws on when it has one, and when its author last saved it. */
public record QuoteCardResponse(QuoteCardRequest design, @Nullable String photoUrl, Instant updatedAt) {

    /** A design saved by a newer server keeps the fields this one does not know: they are left out, not refused. */
    static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public static @Nullable QuoteCardResponse read(ResultSet row) throws SQLException {
        Timestamp updated = row.getTimestamp("card_updated_at");

        return read(row.getString("card_design"), row.getString("card_photo"), updated == null ? null : updated.toInstant());
    }

    /** The card of a row read with SQL, null when the quote has no card or its design can no longer be read. */
    static @Nullable QuoteCardResponse read(@Nullable String design, @Nullable String photoUrl,
            @Nullable Instant updatedAt) {
        if (design == null || updatedAt == null) {
            return null;
        }

        try {
            return new QuoteCardResponse(JSON.readValue(design, QuoteCardRequest.class), photoUrl, updatedAt);
        } catch (JacksonException exception) {
            return null;
        }
    }
}
