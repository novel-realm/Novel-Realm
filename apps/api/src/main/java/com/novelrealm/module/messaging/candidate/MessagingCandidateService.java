package com.novelrealm.module.messaging.candidate;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.conversation.ConversationService;
import com.novelrealm.module.messaging.conversation.ConversationService.ConversationProgress;
import com.novelrealm.module.messaging.conversation.ConversationService.FollowProjection;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.module.messaging.settings.MessagingSettingsResponse.EffectiveAudience;
import com.novelrealm.module.messaging.settings.MessagingSettingsService;
import com.novelrealm.platform.web.CursorPageResponse;

/**
 * The members a viewer may pick to write to, each with what a first message would meet: the reach follows the rule of
 * {@link ConversationService#reach}, all it asks answered by the one query that reads the page. A request the viewer declined
 * carries no conversation id: the client opens it again, which brings the request back.
 */
@Service
public class MessagingCandidateService {

    private static final String FOLLOWING = """
            EXISTS (SELECT 1 FROM social_follow fg WHERE fg.follower_id = :viewer AND fg.followed_id = u.id
                AND fg.status = 'FOLLOWING')
            """;
    private static final String COLUMNS = """
            SELECT u.id, u.pseudo, u.avatar_url, CASE WHEN rights.readable THEN u.bio END AS bio,
                EXISTS (SELECT 1 FROM social_follow fy WHERE fy.follower_id = u.id AND fy.followed_id = :viewer
                    AND fy.status = 'FOLLOWING') AS follows_you,
            """ + FOLLOWING + """
                AS viewer_follows,
            """ + MessagingSettingsService.effectiveAudience("s.audience", "u.id") + """
                 AS audience, rights.readable,
                CASE WHEN c.first_sender IS NULL THEN 'NEW'
                    WHEN EXISTS (SELECT 1 FROM dm_member w WHERE w.conversation_id = c.id AND w.state <> 'ACTIVE') THEN 'REQUESTED'
                    ELSE 'ACCEPTED' END AS progress,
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
    // Only the selected page needs audience, message settings and the state of its conversations.
    private static final String SEARCH = COLUMNS + """
            FROM (SELECT u.id, u.pseudo, u.avatar_url, u.bio, starts_with(n.name, n.wanted) AS prefix,
                """ + FOLLOWING + """
                 AS following
                FROM users u
                CROSS JOIN LATERAL (SELECT search_fold(u.pseudo) AS name, search_fold(:query) AS wanted OFFSET 0) n
                WHERE u.id <> :viewer AND u.deleted_at IS NULL AND strpos(n.name, n.wanted) > 0
                    AND u.id NOT IN (SELECT member_id FROM social_restrictions_for(:viewer) WHERE blocked)
                ORDER BY following DESC, prefix DESC, lower(u.pseudo), u.id OFFSET :offset LIMIT :limit
            ) u
            """ + JOINS + " ORDER BY u.following DESC, u.prefix DESC, lower(u.pseudo), u.id";

    /** The novels the viewer reads that the member shows in public, as the suggestions of readers count them. */
    private static final String COMMON_NOVELS = """
            WITH mine AS (
                SELECT e.novel_id, max(CASE WHEN r.latest > now() - interval '30 days' THEN 3
                    WHEN r.latest IS NOT NULL THEN 2 ELSE 1 END) AS weight
                FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                LEFT JOIN LATERAL (SELECT max(member_read_at(mc)) AS latest
                    FROM member_chapter mc WHERE mc.member_novel_id = mn.id AND mc.read) r ON true
                WHERE mn.user_id = :viewer AND mn.favorite_at IS NOT NULL
                GROUP BY e.novel_id
            )
            SELECT n.id, n.title, n.cover_image_url AS cover_url, count(*) OVER () AS total
            FROM mine m JOIN social_shown_novels shown ON shown.novel_id = m.novel_id JOIN novels n ON n.id = m.novel_id
            WHERE shown.user_id = :member AND social_can_visit(:viewer, :member)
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

        int offset = CursorPageResponse.offset(cursor);
        var rows = jdbc.sql(SEARCH)
                .param("viewer", viewer).param("query", needle).param("offset", offset).param("limit", limit + 1)
                .query((r, i) -> candidate(r)).list();

        return CursorPageResponse.fromOffset(rows, limit, offset);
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
        var reach = ConversationService.reach(audience, new FollowProjection(following, followsYou), () -> readable,
                ConversationProgress.valueOf(r.getString("progress")));
        var member = new DirectMemberResponse(r.getLong("id"), r.getString("pseudo"), r.getString("avatar_url"), false);

        return new MessagingCandidateResponse(member, r.getString("bio"), followsYou, following, reach,
                r.getObject("conversation_id", Long.class), null);
    }

    private record Edge(long id, MessagingCandidateResponse candidate) {}

    private record CommonRow(CommonNovelsResponse.CommonNovel novel, long total) {}
}
