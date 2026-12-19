package com.novelrealm.module.messaging.candidate;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.candidate.MessagingCandidateResponse.MessagingReach;
import com.novelrealm.module.messaging.conversation.ConversationService;
import com.novelrealm.module.messaging.conversation.ConversationService.FollowProjection;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.module.messaging.settings.MessagingSettingsResponse.EffectiveAudience;
import com.novelrealm.platform.web.CursorPageResponse;

/**
 * The members a viewer may pick to write to, each with what a first message would meet: the reach follows the rule of
 * {@link ConversationService#canWrite}, every rule of a page answered by the one query that reads the page. A request
 * the viewer declined carries no conversation id: the client opens it again, which brings the request back.
 */
@Service
public class MessagingCandidateService {

    private static final String COLUMNS = """
            SELECT u.id, u.pseudo, u.avatar_url, CASE WHEN rights.readable THEN u.bio END AS bio,
                EXISTS (SELECT 1 FROM social_follow fy WHERE fy.follower_id = u.id AND fy.followed_id = :viewer
                    AND fy.status = 'FOLLOWING') AS follows_you,
                EXISTS (SELECT 1 FROM social_follow fg WHERE fg.follower_id = :viewer AND fg.followed_id = u.id
                    AND fg.status = 'FOLLOWING') AS viewer_follows,
                coalesce(s.audience, CASE WHEN social_in_audience(0, u.id) THEN 'EVERYONE' ELSE 'FOLLOWERS' END) AS audience,
                rights.readable, c.first_sender IS NOT NULL AS started,
                CASE WHEN NOT EXISTS (SELECT 1 FROM dm_member d WHERE d.conversation_id = c.id AND d.user_id = :viewer
                    AND d.state = 'DECLINED') THEN c.id END AS conversation_id
            """;
    private static final String JOINS = """
            CROSS JOIN LATERAL (SELECT social_in_audience(:viewer, u.id) AS readable OFFSET 0) rights
            LEFT JOIN dm_settings s ON s.user_id = u.id
            LEFT JOIN dm_conversation c ON c.kind = 'DIRECT' AND c.direct_low = least(:viewer, u.id)
                AND c.direct_high = greatest(:viewer, u.id)
            """;
    private static final String ELIGIBLE = " u.id <> :viewer AND u.deleted_at IS NULL AND NOT social_blocked(:viewer, u.id) ";
    /** The novels the viewer reads that the member shows in public, as the suggestions of readers count them. */
    private static final String COMMON_NOVELS = """
            WITH mine AS (
                SELECT e.novel_id, max(CASE WHEN r.latest > now() - interval '30 days' THEN 3
                    WHEN r.latest IS NOT NULL THEN 2 ELSE 1 END) AS weight
                FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                LEFT JOIN LATERAL (SELECT max(coalesce(mc.finished_at, mc.last_read_at,
                        to_timestamp(mc.read_changed_at / 1000.0))) AS latest
                    FROM member_chapter mc WHERE mc.member_novel_id = mn.id AND mc.read) r ON true
                WHERE mn.user_id = :viewer AND mn.favorite_at IS NOT NULL
                GROUP BY e.novel_id
            ),
            theirs AS (
                SELECT e.novel_id FROM social_shared_shelf s
                    JOIN social_preference p ON p.user_id = s.user_id AND p.share_library
                    JOIN member_category c ON c.id = s.shelf_id AND c.deleted_at IS NULL
                    JOIN member_novel_category x ON x.category_id = c.id AND x.member
                    JOIN member_novel mn ON mn.id = x.member_novel_id AND mn.favorite_at IS NOT NULL
                    JOIN novel_editions e ON e.id = mn.edition_id
                WHERE s.user_id = :member
                UNION SELECT novel_id FROM social_showcase WHERE user_id = :member
                UNION SELECT novel_id FROM review WHERE user_id = :member
                UNION SELECT ch.novel_id FROM chapter_comment c JOIN chapters ch ON ch.id = c.chapter_id
                    WHERE c.user_id = :member AND c.deleted_at IS NULL
                UNION SELECT novel_id FROM social_post WHERE author_id = :member AND hidden_at IS NULL AND deleted_at IS NULL
            )
            SELECT n.id, n.title, n.cover_image_url AS cover_url, count(*) OVER () AS total
            FROM mine m JOIN theirs t ON t.novel_id = m.novel_id JOIN novels n ON n.id = m.novel_id
            WHERE social_can_visit(:viewer, :member)
            ORDER BY m.weight DESC, n.id DESC LIMIT :shown
            """;
    /** The covers a conversation's start card shows. */
    private static final int COMMON_SHOWN = 3;

    private final JdbcClient jdbc;
    private final LocatorService locators;

    MessagingCandidateService(JdbcClient jdbc, LocatorService locators) {
        this.jdbc = jdbc;
        this.locators = locators;
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<MessagingCandidateResponse> list(long viewer, String query, @Nullable String cursor, int limit) {
        CursorPageResponse.limit(limit);
        String needle = query.strip();

        if (needle.isEmpty()) {
            var rows = jdbc.sql(COLUMNS + ", f.id AS edge FROM social_follow f JOIN users u ON u.id = f.followed_id " + JOINS
                    + " WHERE f.follower_id = :viewer AND f.status = 'FOLLOWING' AND f.id < :before AND" + ELIGIBLE
                    + " ORDER BY f.id DESC LIMIT :limit")
                    .param("viewer", viewer).param("before", CursorPageResponse.before(cursor)).param("limit", limit + 1)
                    .query((r, i) -> new Edge(r.getLong("edge"), candidate(r))).list();

            return CursorPageResponse.from(rows, limit, Edge::candidate, edge -> Long.toString(edge.id()));
        }

        var rows = jdbc.sql(COLUMNS + " FROM users u " + JOINS + " WHERE" + ELIGIBLE + """
                 AND strpos(search_fold(u.pseudo), search_fold(:query)) > 0
                ORDER BY viewer_follows DESC, starts_with(search_fold(u.pseudo), search_fold(:query)) DESC,
                         lower(u.pseudo), u.id LIMIT :limit
                """)
                .param("viewer", viewer).param("query", needle).param("limit", limit)
                .query((r, i) -> candidate(r)).list();

        return new CursorPageResponse<>(rows, null);
    }

    @Transactional(readOnly = true)
    public MessagingCandidateResponse one(long viewer, long member) {
        var candidate = jdbc.sql(COLUMNS + " FROM users u " + JOINS + " WHERE u.id = :member AND" + ELIGIBLE)
                .param("viewer", viewer).param("member", member).query((r, i) -> candidate(r)).optional()
                .orElseThrow(MessagingAccessService::unavailable);

        return candidate.withCommonNovels(commonNovels(viewer, member));
    }

    private CommonNovelsResponse commonNovels(long viewer, long member) {
        var rows = jdbc.sql(COMMON_NOVELS).param("viewer", viewer).param("member", member).param("shown", COMMON_SHOWN)
                .query((r, i) -> new CommonRow(new CommonNovelsResponse.CommonNovel(r.getLong("id"), r.getString("title"),
                        r.getString("cover_url"), null), r.getLong("total"))).list();

        if (rows.isEmpty()) {
            return CommonNovelsResponse.NONE;
        }

        var located = locators.locate(rows, row -> row.novel().id());

        return new CommonNovelsResponse(rows.getFirst().total(), rows.stream().map(CommonRow::novel)
                .map(novel -> new CommonNovelsResponse.CommonNovel(novel.id(), novel.title(), novel.coverUrl(),
                        located.novel(novel.id())))
                .toList());
    }

    private static MessagingCandidateResponse candidate(ResultSet r) throws SQLException {
        boolean followsYou = r.getBoolean("follows_you");
        boolean following = r.getBoolean("viewer_follows");
        boolean readable = r.getBoolean("readable");
        var audience = EffectiveAudience.valueOf(r.getString("audience"));
        boolean allowed = ConversationService.canWrite(audience, new FollowProjection(following, followsYou), () -> readable);
        MessagingReach reach = !allowed ? MessagingReach.CLOSED
                : !followsYou && !r.getBoolean("started") ? MessagingReach.REQUEST : MessagingReach.OPEN;
        var member = new DirectMemberResponse(r.getLong("id"), r.getString("pseudo"), r.getString("avatar_url"), false);

        return new MessagingCandidateResponse(member, r.getString("bio"), followsYou, following, reach,
                r.getObject("conversation_id", Long.class), null);
    }

    private record Edge(long id, MessagingCandidateResponse candidate) {}

    private record CommonRow(CommonNovelsResponse.CommonNovel novel, long total) {}
}
