package com.novelrealm.module.social.suggestion;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.member.MemberFaceResponse;
import com.novelrealm.module.social.member.MemberSummaryResponse;
import com.novelrealm.module.social.suggestion.SuggestionReasonResponse.SuggestionKind;
import com.novelrealm.platform.web.CursorPageResponse;

/**
 * The members suggested to a viewer, computed on read. Every signal is read for the viewer {@code :viewer}; the shared
 * novels and the recent acts of a member count only when the viewer can read that member, so a private profile is
 * never suggested through its books. A novel of the viewer's library weighs more while they read it: most when they
 * read a chapter of it within the month, less when they read one before, least when they read none.
 */
@Service
class MemberSuggestionService {

    /** Suggestions past this rank say little: the list stops there. */
    static final int DEPTH = 100;

    private static final String SIGNALS = """
            mine AS (
                SELECT e.novel_id, max(CASE WHEN r.latest > now() - interval '30 days' THEN 3
                    WHEN r.latest IS NOT NULL THEN 2 ELSE 1 END) AS weight
                FROM member_novel mn JOIN novel_editions e ON e.id = mn.edition_id
                LEFT JOIN LATERAL (SELECT max(coalesce(mc.finished_at, mc.last_read_at,
                        to_timestamp(mc.read_changed_at / 1000.0))) AS latest
                    FROM member_chapter mc WHERE mc.member_novel_id = mn.id AND mc.read) r ON true
                WHERE mn.user_id = :viewer AND mn.favorite_at IS NOT NULL
                GROUP BY e.novel_id
            ),
            public_novels AS (
                SELECT x.user_id, e.novel_id FROM social_shared_shelf s
                    JOIN social_preference p ON p.user_id = s.user_id AND p.share_library
                    JOIN member_category c ON c.id = s.shelf_id AND c.deleted_at IS NULL
                    JOIN member_novel_category x ON x.category_id = c.id AND x.member
                    JOIN member_novel mn ON mn.id = x.member_novel_id AND mn.favorite_at IS NOT NULL
                    JOIN novel_editions e ON e.id = mn.edition_id
                WHERE e.novel_id IN (SELECT novel_id FROM mine)
                UNION SELECT user_id, novel_id FROM social_showcase WHERE novel_id IN (SELECT novel_id FROM mine)
                UNION SELECT user_id, novel_id FROM review WHERE novel_id IN (SELECT novel_id FROM mine)
                UNION SELECT c.user_id, ch.novel_id FROM chapter_comment c JOIN chapters ch ON ch.id = c.chapter_id
                    WHERE c.deleted_at IS NULL AND ch.novel_id IN (SELECT novel_id FROM mine)
                UNION SELECT author_id, novel_id FROM social_post
                    WHERE hidden_at IS NULL AND deleted_at IS NULL AND novel_id IN (SELECT novel_id FROM mine)
            ),
            shared AS (
                SELECT pn.user_id, sum(m.weight) AS score, count(*) AS novel_count,
                    array_agg(pn.novel_id ORDER BY m.weight DESC, pn.novel_id DESC) AS novels
                FROM public_novels pn JOIN mine m ON m.novel_id = pn.novel_id
                WHERE pn.user_id <> :viewer GROUP BY pn.user_id
            ),
            via AS (
                SELECT f.followed_id AS user_id, count(*) AS face_count,
                    array_agg(f.follower_id ORDER BY f.id DESC) AS faces
                FROM social_follow f
                JOIN social_follow v ON v.followed_id = f.follower_id AND v.follower_id = :viewer AND v.status = 'FOLLOWING'
                WHERE f.status = 'FOLLOWING' AND NOT social_hidden(:viewer, f.follower_id)
                GROUP BY f.followed_id
            ),
            fans AS (SELECT follower_id AS user_id FROM social_follow WHERE followed_id = :viewer AND status = 'FOLLOWING'),
            acts AS (
                SELECT user_id, max(at) AS latest FROM (
                    SELECT author_id AS user_id, published_at AS at FROM social_post WHERE hidden_at IS NULL AND deleted_at IS NULL
                    UNION ALL SELECT user_id, CAST(created_at AS timestamptz) FROM chapter_comment WHERE deleted_at IS NULL
                    UNION ALL SELECT user_id, CAST(updated_at AS timestamptz) FROM review
                ) a GROUP BY user_id
            )""";

    private static final String CANDIDATES = """
            SELECT u.id, u.pseudo, u.avatar_url, CASE WHEN r.allowed THEN u.bio END AS bio, 'NONE' AS relation,
                fa.user_id IS NOT NULL AS follows_you, coalesce(p.private_profile, false) AS private_profile, false AS muted,
                coalesce(s.novel_count, 0) AS novel_count, s.novels, coalesce(v.face_count, 0) AS face_count, v.faces,
                coalesce(r.allowed AND a.latest > now() - interval '30 days', false) AS active
            FROM pool JOIN users u ON u.id = pool.user_id
            CROSS JOIN LATERAL (SELECT social_in_audience(:viewer, u.id) AS allowed OFFSET 0) r
            LEFT JOIN social_preference p ON p.user_id = u.id
            LEFT JOIN shared s ON s.user_id = u.id AND r.allowed
            LEFT JOIN via v ON v.user_id = u.id
            LEFT JOIN fans fa ON fa.user_id = u.id
            LEFT JOIN acts a ON a.user_id = u.id
            %s
            WHERE u.deleted_at IS NULL AND u.id <> :viewer AND NOT social_hidden(:viewer, u.id)
              AND NOT EXISTS (SELECT 1 FROM social_follow WHERE follower_id = :viewer AND followed_id = u.id)
              AND NOT EXISTS (SELECT 1 FROM social_suggestion_dismissal d WHERE d.user_id = :viewer AND d.member_id = u.id)
              %s
            ORDER BY %s DESC, CASE WHEN r.allowed THEN a.latest END DESC NULLS LAST, u.id DESC
            """;

    private static final String NOVELS = "coalesce(s.score, 0)";
    private static final String FOLLOWS_YOU = "CASE WHEN fa.user_id IS NOT NULL THEN 4 ELSE 0 END";

    /** The viewer's own suggestions: a member with at least one signal, paged by rank up to the hundredth. */
    private static final String FOR_VIEWER = "WITH " + SIGNALS + """
            ,
            pool AS (
                SELECT user_id FROM shared UNION SELECT user_id FROM via UNION SELECT user_id FROM fans
                UNION SELECT user_id FROM acts WHERE latest > now() - interval '30 days'
            )
            """ + CANDIDATES.formatted("",
            "AND (s.user_id IS NOT NULL OR v.user_id IS NOT NULL OR fa.user_id IS NOT NULL OR (r.allowed AND a.latest > now() - interval '30 days'))",
            NOVELS + " + 2 * least(coalesce(v.face_count, 0), 5) + " + FOLLOWS_YOU
                    + " + CASE WHEN r.allowed AND a.latest > now() - interval '30 days' THEN 1 ELSE 0 END")
            + "OFFSET :offset LIMIT :limit";

    /** Readers close to the profile {@code :profile}: followed by at least two of its followers, or reading as the viewer. */
    private static final String NEAR_PROFILE = "WITH " + SIGNALS + """
            ,
            co AS (
                SELECT g.followed_id AS user_id, count(*) AS co_count
                FROM social_follow pf JOIN social_follow g ON g.follower_id = pf.follower_id AND g.status = 'FOLLOWING'
                WHERE pf.followed_id = :profile AND pf.status = 'FOLLOWING' AND NOT social_hidden(:viewer, pf.follower_id)
                GROUP BY g.followed_id HAVING count(*) >= 2
            ),
            pool AS (SELECT user_id FROM co UNION SELECT user_id FROM shared)
            """ + CANDIDATES.formatted("LEFT JOIN co c ON c.user_id = u.id",
            "AND u.id <> :profile AND (c.user_id IS NOT NULL OR s.user_id IS NOT NULL)",
            "2 * least(coalesce(c.co_count, 0), 5) + " + NOVELS + " + " + FOLLOWS_YOU)
            + "LIMIT :limit";

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final LocatorService locators;

    MemberSuggestionService(JdbcClient jdbc, SocialAccessService access, LocatorService locators) {
        this.jdbc = jdbc;
        this.access = access;
        this.locators = locators;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    CursorPageResponse<MemberSuggestionResponse> suggestions(String email, @Nullable String cursor, int limit) {
        long viewer = access.viewer(email);
        int offset = CursorPageResponse.offset(cursor);
        int size = Math.min(CursorPageResponse.limit(limit), Math.max(0, DEPTH - offset));

        if (size == 0) {
            return new CursorPageResponse<>(List.of(), null);
        }

        int read = offset + size < DEPTH ? size + 1 : size;
        var rows = jdbc.sql(FOR_VIEWER).param("viewer", viewer).param("offset", offset).param("limit", read)
                .query((r, i) -> Candidate.from(r)).list();

        return CursorPageResponse.fromOffset(responses(rows), size, offset);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<MemberSuggestionResponse> similar(String email, long profile, int limit) {
        long viewer = access.viewer(email);
        access.requireProfile(viewer, profile);
        var rows = jdbc.sql(NEAR_PROFILE).param("viewer", viewer).param("profile", profile)
                .param("limit", CursorPageResponse.limit(limit)).query((r, i) -> Candidate.from(r)).list();

        return responses(rows);
    }

    @Transactional
    void dismiss(String email, long member) {
        long viewer = access.viewer(email);

        access.lockOther(viewer, member);

        jdbc.sql("INSERT INTO social_suggestion_dismissal(user_id, member_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(viewer, member).update();
    }

    @Transactional
    void restore(String email, long member) {
        long viewer = access.viewer(email);
        access.lockOther(viewer, member);
        jdbc.sql("DELETE FROM social_suggestion_dismissal WHERE user_id = ? AND member_id = ?").params(viewer, member).update();
    }

    private List<MemberSuggestionResponse> responses(List<Candidate> rows) {
        var titled = byId(rows.stream().flatMap(row -> row.novels().stream()).collect(Collectors.toSet()),
                "SELECT id, title, cover_image_url AS cover_url, NULL AS novel_ref FROM novels WHERE id IN (:ids)", NovelFaceResponse.class,
                NovelFaceResponse::id);
        var located = locators.locate(titled.keySet(), novel -> novel);
        var novels = titled.values().stream().map(novel -> novel.located(located))
                .collect(Collectors.toMap(NovelFaceResponse::id, Function.identity()));
        var faces = byId(rows.stream().flatMap(row -> row.faces().stream()).collect(Collectors.toSet()),
                "SELECT id, pseudo, avatar_url FROM users WHERE id IN (:ids)", MemberFaceResponse.class, MemberFaceResponse::id);

        return rows.stream().map(row -> new MemberSuggestionResponse(row.member(), row.reason(novels, faces))).toList();
    }

    private <T> Map<Long, T> byId(Collection<Long> ids, String sql, Class<T> type, Function<T, Long> id) {
        if (ids.isEmpty()) {
            return Map.of();
        }

        return jdbc.sql(sql).param("ids", ids).query(type).list().stream().collect(Collectors.toMap(id, Function.identity()));
    }

    /** The novels or faces a reason shows. */
    private static final int SHOWN = 3;

    private record Candidate(MemberSummaryResponse member, long novelCount, List<Long> novels, long faceCount,
            List<Long> faces, boolean active) {

        static Candidate from(ResultSet row) throws SQLException {
            return new Candidate(MemberSummaryResponse.from(row), row.getLong("novel_count"), ids(row.getArray("novels")),
                    row.getLong("face_count"), ids(row.getArray("faces")), row.getBoolean("active"));
        }

        private static List<Long> ids(@Nullable Array array) throws SQLException {
            return array == null ? List.of() : Arrays.stream((Long[]) array.getArray()).filter(Objects::nonNull).limit(SHOWN).toList();
        }

        @Nullable SuggestionReasonResponse reason(Map<Long, NovelFaceResponse> titles, Map<Long, MemberFaceResponse> people) {
            SuggestionKind kind = kind();

            if (kind == null) {
                return null;
            }

            var shown = kind == SuggestionKind.SHARED_NOVELS ? novels.stream().map(titles::get).filter(Objects::nonNull).toList()
                    : List.<NovelFaceResponse>of();
            var followers = kind == SuggestionKind.FOLLOWED_BY ? faces.stream().map(people::get).filter(Objects::nonNull).toList()
                    : List.<MemberFaceResponse>of();

            return new SuggestionReasonResponse(kind, shown, kind == SuggestionKind.SHARED_NOVELS ? novelCount : 0, followers,
                    kind == SuggestionKind.FOLLOWED_BY ? faceCount : 0);
        }

        private @Nullable SuggestionKind kind() {
            if (novelCount > 0) {
                return SuggestionKind.SHARED_NOVELS;
            }

            if (faceCount > 0) {
                return SuggestionKind.FOLLOWED_BY;
            }

            if (member.followsYou()) {
                return SuggestionKind.FOLLOWS_YOU;
            }

            return active ? SuggestionKind.ACTIVE : null;
        }
    }
}
