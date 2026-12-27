package com.novelrealm.module.social.follow;

import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.member.MemberFaceResponse;
import com.novelrealm.module.social.member.MemberSummaryResponse;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
class MemberListService {

    /**
     * {@code ownerColumn} holds the member whose list it is, {@code otherColumn} the members listed; {@code viewerOwns}
     * lists are the viewer's own requests, whatever member the path names.
     */
    enum ListKind {
        FOLLOWERS("followed_id", "follower_id", "FOLLOWING", false),
        FOLLOWING("follower_id", "followed_id", "FOLLOWING", false),
        RECEIVED("followed_id", "follower_id", "REQUESTED", true),
        SENT("follower_id", "followed_id", "REQUESTED", true),
        KNOWN("followed_id", "follower_id", "FOLLOWING", false);

        private final String ownerColumn;
        private final String otherColumn;
        private final String status;
        private final boolean viewerOwns;

        ListKind(String ownerColumn, String otherColumn, String status, boolean viewerOwns) {
            this.ownerColumn = ownerColumn;
            this.otherColumn = otherColumn;
            this.status = status;
            this.viewerOwns = viewerOwns;
        }
    }

    private static final String MARKS = """
            EXISTS (SELECT 1 FROM social_follow WHERE follower_id = u.id AND followed_id = :viewer AND status = 'FOLLOWING')
                AS follows_you, coalesce(p.private_profile, false) AS private_profile,
            social_muted(:viewer, u.id) AS muted, mine.alerts""";

    // The mapper query(MemberFaceResponse.class) uses, typed without the null of a single column.
    private static final RowMapper<MemberFaceResponse> FACES =
            new SimplePropertyRowMapper<>(MemberFaceResponse.class);

    private final JdbcClient jdbc;
    private final SocialAccessService access;

    MemberListService(JdbcClient jdbc, SocialAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    /** Exact pseudos first, then prefixes, then the members the viewer follows, then those who follow the viewer. */
    @Transactional(readOnly = true)
    CursorPageResponse<MemberSummaryResponse> search(String email, String query, @Nullable String cursor, int limit) {
        long viewer = access.viewer(email);
        int offset = CursorPageResponse.offset(cursor);
        var rows = jdbc.sql("""
                SELECT u.id, u.pseudo, u.avatar_url, CASE WHEN social_in_audience(:viewer, u.id) THEN u.bio END AS bio,
                       coalesce(mine.status, 'NONE') AS relation, %s
                FROM users u LEFT JOIN social_follow mine ON mine.followed_id = u.id AND mine.follower_id = :viewer
                LEFT JOIN social_preference p ON p.user_id = u.id
                CROSS JOIN LATERAL (SELECT search_fold(u.pseudo) AS name, (SELECT search_fold(:query)) AS wanted OFFSET 0) n
                WHERE u.deleted_at IS NULL AND u.id <> :viewer
                  AND u.id NOT IN (SELECT member_id FROM social_restrictions_for(:viewer) WHERE blocked)
                  AND :query <> '' AND strpos(n.name, n.wanted) > 0
                ORDER BY CASE WHEN n.name = n.wanted THEN 0 WHEN starts_with(n.name, n.wanted) THEN 1 ELSE 2 END,
                         coalesce(mine.status = 'FOLLOWING', false) DESC, follows_you DESC, length(u.pseudo), u.id DESC
                OFFSET :offset LIMIT :limit
                """.formatted(MARKS))
                .param("viewer", viewer).param("query", query.strip()).param("offset", offset)
                .param("limit", CursorPageResponse.limit(limit) + 1).query((r, i) -> MemberSummaryResponse.from(r)).list();

        return CursorPageResponse.fromOffset(rows, limit, offset);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    CursorPageResponse<MemberSummaryResponse> list(String email, long member, ListKind kind, String query,
            @Nullable String cursor, int limit) {
        long viewer = access.viewer(email);
        long owner = kind.viewerOwns ? viewer : member;
        access.requireProfile(viewer, owner);
        String known = kind == ListKind.KNOWN ? "AND mine.status = 'FOLLOWING'" : "";

        var rows = jdbc.sql("""
                SELECT f.id AS edge, u.id, u.pseudo, u.avatar_url,
                    CASE WHEN social_in_audience(:viewer, u.id) THEN u.bio END AS bio,
                    CASE WHEN u.id = :viewer THEN 'SELF' ELSE coalesce(mine.status, 'NONE') END AS relation, %s
                FROM social_follow f JOIN users u ON u.id = f.%s
                LEFT JOIN social_follow mine ON mine.follower_id = :viewer AND mine.followed_id = u.id
                LEFT JOIN social_preference p ON p.user_id = u.id
                WHERE f.%s = :owner AND f.status = :status AND f.id < :before %s
                  AND NOT social_blocked(:viewer, u.id) AND strpos(search_fold(u.pseudo), search_fold(:query)) > 0
                ORDER BY f.id DESC LIMIT :limit
                """.formatted(MARKS, kind.otherColumn, kind.ownerColumn, known))
                .param("viewer", viewer).param("owner", owner).param("status", kind.status)
                .param("query", query.strip()).param("before", CursorPageResponse.before(cursor))
                .param("limit", CursorPageResponse.limit(limit) + 1)
                .query((r, i) -> new Entry(r.getLong("edge"), MemberSummaryResponse.from(r))).list();

        return CursorPageResponse.from(rows, limit, Entry::member, entry -> Long.toString(entry.edge()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    FollowRequestSummaryResponse requestSummary(String email) {
        long viewer = access.viewer(email);
        var counts = jdbc.sql("""
                SELECT (SELECT count(*) FROM social_follow WHERE followed_id = :viewer AND status = 'REQUESTED'
                        AND NOT social_blocked(:viewer, follower_id)) AS received,
                       (SELECT count(*) FROM social_follow WHERE follower_id = :viewer AND status = 'REQUESTED'
                        AND NOT social_blocked(:viewer, followed_id)) AS sent
                """).param("viewer", viewer).query((r, i) -> new long[] {r.getLong("received"), r.getLong("sent")}).single();
        var faces = jdbc.sql("""
                SELECT u.id, u.pseudo, u.avatar_url FROM social_follow f JOIN users u ON u.id = f.follower_id
                WHERE f.followed_id = :viewer AND f.status = 'REQUESTED' AND NOT social_blocked(:viewer, u.id)
                ORDER BY f.id DESC LIMIT 3
                """).param("viewer", viewer).query(FACES).list();

        return new FollowRequestSummaryResponse(counts[0], counts[1], faces);
    }

    private record Entry(long edge, MemberSummaryResponse member) {}
}
