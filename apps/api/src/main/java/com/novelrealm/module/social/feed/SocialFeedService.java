package com.novelrealm.module.social.feed;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.passage.quotecard.QuoteCardResponse;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialPostResponse.PostBookResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostContentResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostMediaResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostShape;
import com.novelrealm.module.social.feed.SocialPostResponse.PostVeilResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
@Transactional(readOnly = true)
public class SocialFeedService {

    /**
     * A post anchored to a chapter passes the spoiler gate of the database, {@code spoiler_open}, unless the viewer asked
     * to reveal it. A written review also needs a whole edition read, as on the novel page. A rating alone stays
     * public. OFFSET 0 keeps PostgreSQL from repeating the gate for every column that uses it.
     */
    private static final String POST_ROWS = """
            FROM %s JOIN users u ON u.id = p.author_id
            LEFT JOIN novels n ON n.id = p.novel_id
            LEFT JOIN chapters c ON c.id = p.chapter_id
            LEFT JOIN passage_annotation q ON q.id = p.quote_id
            LEFT JOIN quote_card qc ON qc.quote_id = p.quote_id
            LEFT JOIN review r ON r.id = p.review_id
            CROSS JOIN LATERAL (SELECT (p.is_spoiler OR coalesce(q.is_spoiler, false)) AS marked) mark
            CROSS JOIN LATERAL (
                SELECT (:reveal OR p.author_id = :viewer OR (
                    spoiler_open(:viewer, p.author_id, p.chapter_id, mark.marked)
                    AND ((NOT p.review_gate AND (p.review_id IS NULL OR (r.body IS NULL AND p.body IS NULL)))
                        OR social_review_open(:viewer, p.novel_id, mark.marked))
                )) AS open OFFSET 0
            ) gate
            """;

    private static final String ALL_POSTS = "social_post p";
    private static final String VISIBLE = POST_ROWS.formatted(ALL_POSTS) + """
            WHERE social_post_listed(:viewer, p) AND CASE WHEN u.deleted_at IS NULL
                THEN social_can_visit(:viewer, p.author_id) ELSE social_can_read(:viewer, p.author_id) END
            """;

    private static final String PROJECTION = """
            SELECT p.id, coalesce(p.removed_attachment, p.kind) AS kind, p.author_id, u.pseudo, u.avatar_url,
                u.deleted_at IS NOT NULL AS author_deleted,
                p.published_at, p.hidden_at IS NOT NULL AS taken_down, p.deleted_at IS NOT NULL AS deleted,
                p.removed_attachment IS NOT NULL AS attachment_deleted,
                n.id AS novel_id, n.title, n.cover_image_url AS cover, p.chapter_id, c.chapter_number,
                c.id IS NOT NULL AND c.source_number IS NULL AS chapter_unnumbered, gate.open, mark.marked,
                p.author_id = :viewer AS mine,
                CASE WHEN gate.open THEN p.body END AS body, CASE WHEN gate.open THEN q.quoted_text END AS quoted_text,
                CASE WHEN gate.open THEN r.body END AS review_text, CASE WHEN gate.open THEN r.rating END AS rating,
                CASE WHEN gate.open THEN p.quote_id END AS quote_id, p.review_id,
                CASE WHEN gate.open THEN qc.design END AS card_design, qc.photo_url AS card_photo,
                qc.updated_at AS card_updated_at, CASE WHEN gate.open THEN c.title END AS chapter_title,
                n.author AS novel_author,
                (SELECT coalesce(json_agg(json_build_object('url', m.url, 'width', m.width, 'height', m.height,
                    'colour', m.colour, 'alt', m.alt) ORDER BY m.position), '[]'::json)
                    FROM social_media m WHERE m.post_id = p.id)::text AS media,
                EXISTS (SELECT 1 FROM social_reaction WHERE post_id = p.id AND user_id = :viewer) AS reacted,
                (SELECT count(*) FROM social_reaction WHERE post_id = p.id AND NOT social_hidden(:viewer, user_id)) AS reaction_count,
                (SELECT count(*) FROM social_reply rp WHERE rp.post_id = p.id AND social_reply_visible(:viewer, rp)) AS reply_count
            """;

    /**
     * The posts of « Abonnements », which start from the members the viewer follows, and the viewer: the newest posts
     * of each past the cursor, through social_post_author, then the newest of all. Scanning every post of the site and
     * testing each with social_can_read made the page cost grow with the site rather than with the follows: 200 ms for
     * 21 posts out of 4,000 in the load test. social_can_read depends on the author alone, so it runs once per member
     * here. The post filter runs before each member's cut so a hidden post never pushes an older one off the page.
     * The posts come first in the FROM list, so that the
     * planner joins the rest to this page rather than to every post.
     */
    private static final String FOLLOWED = """
            (SELECT newest.id
                FROM (SELECT followed_id AS id FROM social_follow WHERE follower_id = :viewer AND status = 'FOLLOWING'
                    UNION ALL SELECT :viewer) member
                CROSS JOIN LATERAL (SELECT own.id, own.published_at FROM social_post own
                    WHERE own.author_id = member.id AND social_post_listed(:viewer, own)
                      AND (cast(:time AS timestamptz) IS NULL OR (own.published_at, own.id) < (:time, :id))
                    ORDER BY own.published_at DESC, own.id DESC LIMIT :limit) newest
                WHERE social_can_read(:viewer, member.id)
                ORDER BY newest.published_at DESC, newest.id DESC LIMIT :limit) page
            JOIN social_post p ON p.id = page.id""";

    /** The tallest and the widest a single image is drawn, 4:5 and 1.91:1, as Instagram clamps them. */
    private static final float TALLEST = 0.8f;
    private static final float WIDEST = 1.91f;

    /** Two to four images share one 4:3 block. */
    private static final float GRID = 4f / 3f;

    private static final List<String> ALL_KINDS = Arrays.stream(SocialPostKind.values()).map(Enum::name).toList();

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final LocatorService locators;

    SocialFeedService(JdbcClient jdbc, SocialAccessService access, LocatorService locators) {
        this.jdbc = jdbc;
        this.access = access;
        this.locators = locators;
    }

    /** « Abonnements » holds the members followed and the viewer's own posts; « Communauté » every readable post. */
    CursorPageResponse<SocialPostResponse> feed(String email, String scope, @Nullable String cursor, int limit) {
        long viewer = access.viewer(email);
        var query = switch (scope.toLowerCase(Locale.ROOT)) {
            case "community" -> new PageQuery(viewer, ALL_POSTS,
                    " AND social_can_read(:viewer, p.author_id) AND social_post_listed(:viewer, p) ", 0, ALL_KINDS);
            case "following" -> new PageQuery(viewer, FOLLOWED, "", 0, ALL_KINDS);
            default -> throw SocialAccessService.invalid(SocialErrorKind.UNKNOWN_FEED);
        };

        return page(query, cursor, limit);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    CursorPageResponse<SocialPostResponse> byMember(String email, long member, MemberPostsRequest request) {
        long viewer = access.profileViewer(email, member, request.preview());
        access.requireProfile(viewer, member);

        String filter = """
                 AND p.author_id = :member AND p.kind IN (:kinds) AND p.deleted_at IS NULL AND social_post_listed(:viewer, p)
                """;

        return page(new PageQuery(viewer, ALL_POSTS, filter, member, request.kinds()),
                request.cursor(), request.limit());
    }

    public SocialPostResponse post(long viewer, long post, boolean reveal) {
        var found = jdbc.sql(PROJECTION + VISIBLE + " AND p.id = :post").param("viewer", viewer).param("reveal", reveal)
                .param("post", post).query(SocialFeedService::readPost).optional().orElseThrow(SocialAccessService::unavailable);

        return located(List.of(found)).getFirst();
    }

    /** The posts among {@code ids} the viewer may read, by id: one deleted or out of their reach is absent. */
    public Map<Long, SocialPostResponse> posts(long viewer, Collection<Long> ids, boolean reveal) {
        if (ids.isEmpty()) {
            return Map.of();
        }

        var found = jdbc.sql(PROJECTION + VISIBLE + " AND p.id IN (:posts)").param("viewer", viewer).param("reveal", reveal)
                .param("posts", ids).query(SocialFeedService::readPost).list();

        return located(found).stream().collect(Collectors.toMap(SocialPostResponse::id, Function.identity()));
    }

    SocialPostResponse post(String email, long post, boolean reveal) {
        return post(access.viewer(email), post, reveal);
    }

    /** A post its author reads as members see it, for the one they pinned to the profile they preview. */
    SocialPostResponse preview(String email, long post) {
        long author = jdbc.sql("SELECT author_id FROM social_post WHERE id = ?").param(post).query(Long.class).optional()
                .orElseThrow(SocialAccessService::unavailable);

        return post(access.profileViewer(email, author, true), post, false);
    }

    private CursorPageResponse<SocialPostResponse> page(PageQuery query, @Nullable String cursor, int limit) {
        var before = FeedCursorRequest.parse(cursor);
        var rows = jdbc.sql(PROJECTION + POST_ROWS.formatted(query.posts()) + """
                 WHERE (cast(:time AS timestamptz) IS NULL OR (p.published_at, p.id) < (:time, :id))
                """ + query.filter() + """
                 ORDER BY p.published_at DESC, p.id DESC LIMIT :limit
                """).param("time", before.time()).param("id", before.id()).param("member", query.member())
                .param("kinds", query.kinds()).param("viewer", query.viewer()).param("reveal", false)
                .param("limit", CursorPageResponse.limit(limit) + 1)
                .query(SocialFeedService::readPost).list();

        var page = CursorPageResponse.from(rows, limit, Function.identity(), FeedCursorRequest::after);

        return new CursorPageResponse<>(located(page.items()), page.nextCursor());
    }

    /**
     * The posts with the locators of their books, read in one batch for the page. The chapter of a veiled post is
     * located too, for the edition it names; its own locator stays out, since it carries its title.
     */
    private List<SocialPostResponse> located(List<SocialPostResponse> posts) {
        List<PostBookResponse> books = posts.stream().map(SocialPostResponse::book).filter(Objects::nonNull).toList();
        LocatorProjection located = locators.locate(books, PostBookResponse::novelId, PostBookResponse::chapterId);

        return posts.stream().map(post -> post.located(located)).toList();
    }

    /** A row of {@link #PROJECTION}: the content when the gate is open, else the veil that keeps its room. */
    private static SocialPostResponse readPost(ResultSet row, int index) throws SQLException {
        boolean deleted = row.getBoolean("deleted");
        boolean detached = row.getBoolean("attachment_deleted");
        var author = deleted ? new SocialActorResponse(0L, "", null, false)
                : new SocialActorResponse(row.getLong("author_id"), row.getString("pseudo"),
                row.getString("avatar_url"), row.getBoolean("author_deleted"));
        var kind = SocialPostKind.valueOf(row.getString("kind"));
        boolean open = row.getBoolean("open");
        List<PostMediaResponse> media = media(row.getString("media"));
        Long review = row.getObject("review_id", Long.class);
        var content = open && !deleted ? new PostContentResponse(row.getString("body"), row.getString("quoted_text"),
                row.getString("review_text"), row.getObject("rating", Integer.class), row.getObject("quote_id", Long.class),
                review, media, card(row)) : null;

        return new SocialPostResponse(row.getLong("id"), kind, author, row.getTimestamp("published_at").toInstant(),
                deleted ? null : book(row), !open, content, open ? null : veil(detached ? SocialPostKind.NOTE : kind, media, review),
                !deleted && row.getBoolean("mine"),
                row.getBoolean("taken_down"), row.getBoolean("reacted"), row.getLong("reaction_count"),
                row.getLong("reply_count"), row.getBoolean("marked"), deleted, detached);
    }

    private static PostVeilResponse veil(SocialPostKind kind, List<PostMediaResponse> media, @Nullable Long review) {
        if (media.isEmpty()) {
            return new PostVeilResponse(kind == SocialPostKind.QUOTE ? PostShape.QUOTE : PostShape.TEXT, null, null, review);
        }

        var first = media.getFirst();
        float ratio = media.size() > 1 ? GRID : Math.clamp((float) first.width() / first.height(), TALLEST, WIDEST);

        return new PostVeilResponse(PostShape.IMAGES, ratio, first.colour(), review);
    }

    private static @Nullable PostBookResponse book(ResultSet row) throws SQLException {
        Long novel = row.getObject("novel_id", Long.class);

        if (novel == null) {
            return null;
        }

        return new PostBookResponse(novel, row.getString("title"), row.getString("cover"),
                row.getObject("chapter_id", Long.class), row.getObject("chapter_number", Integer.class),
                row.getString("chapter_title"), row.getString("novel_author"), null, null,
                row.getBoolean("chapter_unnumbered"));
    }

    private static @Nullable QuoteCardResponse card(ResultSet row) throws SQLException {
        Timestamp updated = row.getTimestamp("card_updated_at");

        return QuoteCardResponse.read(row.getString("card_design"), row.getString("card_photo"),
                updated == null ? null : updated.toInstant());
    }

    private static List<PostMediaResponse> media(String json) {
        return List.of(JsonMapper.shared().readValue(json, PostMediaResponse[].class));
    }

    private record PageQuery(long viewer, String posts, String filter, long member, List<String> kinds) {}
}
