package com.novelrealm.module.passage.quotecard.style;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.passage.quotecard.recipe.CardRecipeLookRequest;

record CardStyleResponse(long id, String name, CardRecipeLookRequest look, @Nullable String painting, boolean first) {

    static CardStyleResponse read(ResultSet row, int index) throws SQLException {
        var look = JsonMapper.shared().readValue(row.getString("look"), CardRecipeLookRequest.class);

        return new CardStyleResponse(row.getLong("id"), row.getString("name"), look, row.getString("painting"),
                row.getBoolean("first"));
    }
}
