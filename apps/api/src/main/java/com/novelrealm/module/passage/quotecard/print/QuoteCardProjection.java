package com.novelrealm.module.passage.quotecard.print;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;

/** Both representations come from the same print, including a design completed by a second phone. */
public record QuoteCardProjection(@Nullable QuoteCardResponse card, @Nullable QuotePrintResponse print) {

    private static final String PRINTED = """
            q.design AS card_design, q.design_photo AS card_photo, q.designed_at AS card_updated_at,
            q.id AS print_key, q.image_url, q.width, q.height, q.recipe, q.created_at AS printed_at,
            """;

    private static final String SELECTED = """
            , CASE WHEN live.updated_at > q.created_at THEN live.updated_at END AS selected_at
            """;

    /** What the member who made the card reads of it. */
    static final String COLUMNS = PRINTED + "q.photo_url " + SELECTED;

    /**
     * What {@code :viewer} reads of a card in a post or a message. The photo behind it is whole, whatever its author cut
     * or blurred, so it stays theirs: the others have the image.
     */
    private static final String SHARED = PRINTED + "CASE WHEN q.owner_id = :viewer THEN q.photo_url END AS photo_url ";

    public static final String POST_COLUMNS = SHARED + SELECTED;
    public static final String SHARED_COLUMNS = SHARED + ", NULL AS selected_at ";

    public static QuoteCardProjection read(ResultSet row) throws SQLException {
        return new QuoteCardProjection(QuoteCardResponse.read(row), QuotePrintResponse.read(row));
    }
}
