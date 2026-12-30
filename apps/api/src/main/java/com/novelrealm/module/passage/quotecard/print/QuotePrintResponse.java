package com.novelrealm.module.passage.quotecard.print;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest;

public record QuotePrintResponse(long id, String imageUrl, int width, int height, CardRecipeRequest recipe,
        @Nullable String photoUrl, Instant createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Instant selectedAt) {

    static @Nullable QuotePrintResponse read(ResultSet row) throws SQLException {
        String image = row.getString("image_url");

        if (image == null) {
            return null;
        }

        var selected = row.getTimestamp("selected_at");

        return new QuotePrintResponse(row.getLong("print_key"), image, row.getInt("width"), row.getInt("height"),
                JsonMapper.shared().readValue(row.getString("recipe"), CardRecipeRequest.class), row.getString("photo_url"),
                row.getTimestamp("printed_at").toInstant(), selected == null ? null : selected.toInstant());
    }
}
