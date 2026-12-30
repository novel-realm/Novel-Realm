package com.novelrealm.module.social.feed;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;
import com.novelrealm.module.social.feed.SocialPostResponse.PostBookResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostContentResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostGifResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostMediaResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostShape;
import com.novelrealm.module.social.feed.SocialPostResponse.PostVeilResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;

final class SocialPostProjection {

    /** The tallest and the widest a single image is drawn, 4:5 and 1.91:1, as Instagram clamps them. */
    private static final float TALLEST = 0.8f;
    private static final float WIDEST = 1.91f;

    /** Two to four images share one 4:3 block. */
    private static final float GRID = 4f / 3f;

    private SocialPostProjection() {}

    static SocialPostResponse read(ResultSet row, int index) throws SQLException {
        boolean deleted = row.getBoolean("deleted");
        boolean detached = row.getBoolean("attachment_deleted");
        var author = deleted ? new SocialActorResponse(0L, "", null, false)
                : new SocialActorResponse(row.getLong("author_id"), row.getString("pseudo"),
                row.getString("avatar_url"), row.getBoolean("author_deleted"));
        var kind = SocialPostKind.valueOf(row.getString("kind"));
        boolean open = row.getBoolean("open");
        List<PostMediaResponse> media = List.of(JsonMapper.shared().readValue(row.getString("media"), PostMediaResponse[].class));
        Long review = row.getObject("review_id", Long.class);
        Integer rating = row.getObject("rating", Integer.class);
        var content = open && !deleted ? content(row, media, review, rating) : null;
        var veil = open ? null : row.getBoolean("has_gif") ? PostGifResponse.veil(row)
                : veil(detached ? SocialPostKind.NOTE : kind, media, review, rating);

        return new SocialPostResponse(row.getLong("id"), kind, author, row.getTimestamp("published_at").toInstant(),
                deleted ? null : book(row), !open, content, veil,
                !deleted && row.getBoolean("mine"),
                row.getBoolean("taken_down"), row.getBoolean("reacted"), row.getLong("reaction_count"),
                row.getLong("reply_count"), row.getBoolean("marked"), deleted, detached,
                row.getBoolean("edited"), row.getTimestamp("updated_at").toInstant());
    }

    private static PostContentResponse content(ResultSet row, List<PostMediaResponse> media, @Nullable Long review,
            @Nullable Integer rating) throws SQLException {
        String links = row.getString("mentions");
        var card = QuoteCardProjection.read(row);

        return new PostContentResponse(row.getString("body"), row.getString("quoted_text"),
                row.getString("review_text"), rating, row.getObject("quote_id", Long.class),
                review, media, card.card(), PostGifResponse.read(row),
                links == null ? List.of() : List.of(JsonMapper.shared().readValue(links, MentionResponse[].class)), card.print());
    }

    private static PostVeilResponse veil(SocialPostKind kind, List<PostMediaResponse> media, @Nullable Long review,
            @Nullable Integer rating) {
        if (media.isEmpty()) {
            return new PostVeilResponse(kind == SocialPostKind.QUOTE ? PostShape.QUOTE : PostShape.TEXT, null, null, review, rating);
        }

        var first = media.getFirst();
        float ratio = media.size() > 1 ? GRID : Math.clamp((float) first.width() / first.height(), TALLEST, WIDEST);

        return new PostVeilResponse(PostShape.IMAGES, ratio, first.colour(), review, rating);
    }

    private static @Nullable PostBookResponse book(ResultSet row) throws SQLException {
        Long novel = row.getObject("novel_id", Long.class);

        if (novel == null) {
            return null;
        }

        var number = row.getBigDecimal("source_number");

        return new PostBookResponse(novel, row.getString("title"), row.getString("cover"),
                row.getObject("chapter_id", Long.class), row.getObject("chapter_number", Integer.class),
                row.getString("chapter_title"), row.getString("novel_author"), null, null,
                row.getObject("chapter_id") != null && number == null, number);
    }
}
