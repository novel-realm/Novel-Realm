package com.novelrealm.module.social.member;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.member.MemberProfileResponse.MemberAction;
import com.novelrealm.module.social.member.MemberProfileResponse.MemberAudience;
import com.novelrealm.module.social.member.MemberProfileResponse.MemberSection;
import com.novelrealm.module.social.member.MemberProfileResponse.ProfileTabKind;
import com.novelrealm.module.social.member.MemberProfileResponse.SharedShelfNovelResponse;
import com.novelrealm.module.social.member.MemberProfileResponse.SharedShelfResponse;
import com.novelrealm.module.social.member.MemberProfileResponse.ShowcaseNovelResponse;
import com.novelrealm.module.social.member.MemberSummaryResponse.MemberRelationStatus;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class MemberProfileService {

    // The mapper query(ShowcaseNovelResponse.class) uses, typed without the null of a single column.
    private static final RowMapper<ShowcaseNovelResponse> SHOWCASE_NOVELS =
            new SimplePropertyRowMapper<>(ShowcaseNovelResponse.class);

    // A personal server never reports a sheet, and nothing else tells it from the other sources of a repository, whose
    // fixed names alone hold a colon: their novels wait for a sheet before anyone sees them on a shelf.
    private static final String SHOWN_NOVEL = """
            mn.favorite_at IS NOT NULL AND (mn.edition_id IS NOT NULL OR strpos(mn.source, ':') = 0)
            """;

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final LocatorService locators;

    MemberProfileService(JdbcClient jdbc, SocialAccessService access, LocatorService locators) {
        this.jdbc = jdbc;
        this.access = access;
        this.locators = locators;
    }

    MemberProfileResponse profile(String email, long member, boolean preview) {
        long viewer = access.profileViewer(email, member, preview);
        Profile profile = jdbc.sql("""
                SELECT u.id, u.pseudo, u.avatar_url,
                    CASE WHEN rights.allowed THEN u.bio END AS bio, CASE WHEN rights.allowed THEN u.banner_url END AS banner,
                    CASE WHEN u.id = :viewer THEN 'SELF' ELSE coalesce(f.status, 'NONE') END AS relation, f.alerts,
                    coalesce(p.private_profile, false) AS private_profile, coalesce(p.share_library, false) AS share,
                    coalesce(p.show_comments, false) AS show_comments, coalesce(p.show_stats, false) AS show_stats,
                    p.accent, p.pinned_post_id, u.created_at, rights.allowed,
                    social_muted(:viewer, u.id) AS muted,
                    EXISTS (SELECT 1 FROM social_report WHERE reporter_id = :viewer AND kind = 'MEMBER' AND target_id = u.id
                        AND reviewed_at IS NULL AND expired_at IS NULL) AS reported,
                    EXISTS (SELECT 1 FROM social_follow WHERE follower_id = u.id AND followed_id = :viewer
                        AND status = 'FOLLOWING') AS follows_you,
                    EXISTS (SELECT 1 FROM social_restriction WHERE owner_id = :viewer AND member_id = u.id
                        AND kind = 'BLOCK') AS blocked
                FROM users u LEFT JOIN social_preference p ON p.user_id = u.id
                LEFT JOIN social_follow f ON f.followed_id = u.id AND f.follower_id = :viewer
                CROSS JOIN LATERAL (SELECT social_can_visit(:viewer, u.id) AS allowed OFFSET 0) rights
                WHERE u.id = :member AND u.deleted_at IS NULL AND NOT EXISTS (SELECT 1 FROM social_restriction WHERE owner_id = u.id
                    AND member_id = :viewer AND kind = 'BLOCK')
                """).param("member", member).param("viewer", viewer)
                .query((r, i) -> new Profile(MemberSummaryResponse.from(r), r.getString("banner"), r.getBoolean("private_profile"),
                        r.getBoolean("share"), r.getBoolean("allowed"), r.getBoolean("muted"), r.getBoolean("reported"),
                        r.getBoolean("follows_you"), r.getBoolean("blocked"),
                        new Customisation(r.getBoolean("show_comments"), r.getBoolean("show_stats"), r.getString("accent"),
                                r.getObject("pinned_post_id", Long.class), r.getTimestamp("created_at").toInstant())))
                .optional().orElseThrow(SocialAccessService::unavailable);

        var showcase = profile.allowed() ? showcase(member) : List.<ShowcaseNovelResponse>of();
        var shelves = profile.allowed() && profile.share() ? shelves(member) : List.<SharedShelfResponse>of();
        Counts counts = profile.allowed() ? counts(viewer, member) : new Counts(null, null);
        Known known = profile.allowed() && viewer != member && viewer != 0 ? known(viewer, member) : new Known(List.of(), 0);
        var sections = new ArrayList<MemberSection>();

        if (profile.allowed()) {
            sections.add(MemberSection.OVERVIEW);
            sections.add(MemberSection.ACTIVITY);
        }

        if (!showcase.isEmpty() || viewer == member) {
            sections.add(MemberSection.SHOWCASE);
        }

        if (!shelves.isEmpty()) {
            sections.add(MemberSection.LIBRARY);
        }

        if (viewer == member) {
            sections.add(MemberSection.NOTEBOOK);
        }

        boolean self = viewer == member;
        Customisation look = profile.customisation();
        var tabs = profile.allowed() ? tabs(self, look, !shelves.isEmpty()) : List.<ProfileTabKind>of();
        var ownerOnly = tabs.stream().filter(tab -> self && !visibleToMembers(tab, look)).toList();

        return new MemberProfileResponse(profile.identity(), profile.audience(), profile.privateProfile(), profile.banner(),
                counts.followers(), counts.following(), profile.muted(), profile.reported(), sections,
                profile.actions(), showcase, shelves, tabs, ownerOnly, profile.allowed() ? look.accent() : null,
                profile.allowed() ? look.pinnedPostId() : null, profile.allowed() ? look.memberSince() : null,
                profile.allowed() ? postCount(viewer, member) : null, profile.followsYou(), known.faces(), known.count(),
                profile.blocked());
    }

    /** The owner sees every tab; members see the opt-in ones only when the owner chose so. */
    static List<ProfileTabKind> tabs(boolean self, Customisation look, boolean sharedShelves) {
        var tabs = new ArrayList<ProfileTabKind>();

        for (ProfileTabKind tab : ProfileTabKind.values()) {
            boolean shown = tab == ProfileTabKind.LIBRARY ? sharedShelves : self || visibleToMembers(tab, look);

            if (shown) {
                tabs.add(tab);
            }
        }

        return tabs;
    }

    private static boolean visibleToMembers(ProfileTabKind tab, Customisation look) {
        return switch (tab) {
            case COMMENTS -> look.showComments();
            case STATS -> look.showStats();
            default -> true;
        };
    }

    /** The header opens Activity. Quotes have their own tab, and withdrawn threads stay off the profile. */
    private long postCount(long viewer, long member) {
        return jdbc.sql("""
                SELECT count(*) FROM social_post p WHERE p.author_id = ? AND p.kind IN ('NOTE', 'REVIEW')
                    AND p.deleted_at IS NULL AND social_post_listed(?, p)
                """).params(member, viewer).query(Long.class).single();
    }

    CursorPageResponse<SharedShelfNovelResponse> shelf(String email, long member, long shelf, @Nullable String cursor,
            int limit) {
        long viewer = access.viewer(email);
        access.requireProfile(viewer, member);

        boolean shared = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM social_shared_shelf s JOIN social_preference p ON p.user_id = s.user_id
                    JOIN member_category c ON c.id = s.shelf_id AND c.deleted_at IS NULL
                    WHERE s.user_id = ? AND s.shelf_id = ? AND p.share_library)
                """).params(member, shelf).query(Boolean.class).single();

        if (!shared) {
            throw SocialAccessService.unavailable();
        }

        var rows = jdbc.sql("""
                SELECT mn.id AS row_id, e.novel_id, e.id AS edition_id, mn.title, coalesce(mn.author, '') AS author,
                    mn.cover_url, mn.source, mn.address
                FROM member_novel_category x JOIN member_novel mn ON mn.id = x.member_novel_id
                LEFT JOIN novel_editions e ON e.id = mn.edition_id
                WHERE x.user_id = ? AND x.category_id = ? AND x.member AND mn.id < ? AND %s
                ORDER BY mn.id DESC LIMIT ?
                """.formatted(SHOWN_NOVEL))
                .params(member, shelf, CursorPageResponse.before(cursor), CursorPageResponse.limit(limit) + 1)
                .query((r, i) -> new ShelvedNovel(r.getLong("row_id"), r.getObject("novel_id", Long.class),
                        r.getObject("edition_id", Long.class), r.getString("title"), r.getString("author"),
                        r.getString("cover_url"), r.getString("source"), r.getString("address")))
                .list();

        var page = CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.rowId()));
        var located = locators.editions(page.items().stream().map(ShelvedNovel::editionId).filter(Objects::nonNull)
                .toList());

        return new CursorPageResponse<>(page.items().stream().map(row -> new SharedShelfNovelResponse(row.rowId(),
                row.novelId(), row.title(), row.author(), row.coverUrl(),
                row.editionId() == null ? null : located.get(row.editionId()), row.source(), row.address())).toList(),
                page.nextCursor());
    }

    private List<ShowcaseNovelResponse> showcase(long member) {
        return located(jdbc.sql("""
                SELECT n.id, n.title, n.author, n.cover_image_url, NULL AS novel_ref
                FROM social_showcase s JOIN novels n ON n.id = s.novel_id
                WHERE s.user_id = ? ORDER BY s.position
                """).param(member).query(SHOWCASE_NOVELS).list());
    }

    private List<ShowcaseNovelResponse> located(List<ShowcaseNovelResponse> novels) {
        LocatorProjection located = locators.locate(novels, ShowcaseNovelResponse::id);

        return novels.stream().map(novel -> novel.located(located)).toList();
    }

    /**
     * The shelves the member shares, with the novels of their library filed there: a shelf counts and shows the
     * snapshots their devices synced, whether the catalogue holds their edition yet or not, but those of a source of a
     * repository only once it does.
     */
    private List<SharedShelfResponse> shelves(long member) {
        return jdbc.sql("""
                SELECT c.id, c.name, count(mn.id) AS novel_count,
                    (array_remove(array_agg(mn.cover_url ORDER BY mn.id DESC), NULL))[1:4] AS covers
                FROM social_shared_shelf s JOIN member_category c ON c.id = s.shelf_id AND c.deleted_at IS NULL
                LEFT JOIN member_novel_category x ON x.category_id = c.id AND x.member
                LEFT JOIN member_novel mn ON mn.id = x.member_novel_id AND %s
                WHERE s.user_id = ? GROUP BY c.id ORDER BY c.position, c.uuid
                """.formatted(SHOWN_NOVEL))
                .param(member)
                .query((r, i) -> new SharedShelfResponse(r.getLong("id"), r.getString("name"), r.getLong("novel_count"),
                        List.of((String[]) r.getArray("covers").getArray())))
                .list();
    }

    private Counts counts(long viewer, long member) {
        return jdbc.sql("""
                SELECT (SELECT count(*) FROM social_follow WHERE followed_id = :member AND status = 'FOLLOWING'
                        AND NOT social_blocked(:viewer, follower_id)) AS followers,
                       (SELECT count(*) FROM social_follow WHERE follower_id = :member AND status = 'FOLLOWING'
                        AND NOT social_blocked(:viewer, followed_id)) AS following
                """).param("member", member).param("viewer", viewer).query(Counts.class).single();
    }

    /** The member's followers whom the viewer follows, newest edge first. */
    private Known known(long viewer, long member) {
        var faces = jdbc.sql("""
                SELECT u.id, u.pseudo, u.avatar_url, count(*) OVER () AS total
                FROM social_follow f JOIN users u ON u.id = f.follower_id
                JOIN social_follow mine ON mine.follower_id = :viewer AND mine.followed_id = u.id AND mine.status = 'FOLLOWING'
                WHERE f.followed_id = :member AND f.status = 'FOLLOWING' AND NOT social_blocked(:viewer, u.id)
                ORDER BY f.id DESC LIMIT 3
                """).param("viewer", viewer).param("member", member)
                .query((r, i) -> new KnownFace(new MemberFaceResponse(r.getLong("id"), r.getString("pseudo"), r.getString("avatar_url")),
                        r.getLong("total"))).list();

        return new Known(faces.stream().map(KnownFace::face).toList(), faces.isEmpty() ? 0 : faces.getFirst().total());
    }

    /** A novel of a shared shelf, paged by its row among the member's own; the catalogue may not hold it yet. */
    private record ShelvedNovel(long rowId, @Nullable Long novelId, @Nullable Long editionId, String title,
            String author, @Nullable String coverUrl, String source, String address) {}

    private record KnownFace(MemberFaceResponse face, long total) {}

    private record Known(List<MemberFaceResponse> faces, long count) {}

    private record Counts(@Nullable Long followers, @Nullable Long following) {}

    record Customisation(boolean showComments, boolean showStats, @Nullable String accent, @Nullable Long pinnedPostId,
            Instant memberSince) {}

    private record Profile(MemberSummaryResponse identity, @Nullable String banner, boolean privateProfile, boolean share,
            boolean allowed, boolean muted, boolean reported, boolean followsYou, boolean blocked,
            Customisation customisation) {

        MemberAudience audience() {
            if (identity.relation() == MemberRelationStatus.SELF) {
                return MemberAudience.OWNER;
            }

            return allowed ? (privateProfile ? MemberAudience.FOLLOWERS : MemberAudience.MEMBERS) : MemberAudience.LIMITED;
        }

        List<MemberAction> actions() {
            if (identity.relation() == MemberRelationStatus.SELF) {
                return List.of(MemberAction.EDIT, MemberAction.SHARE, MemberAction.SETTINGS);
            }

            // The blocker sees the identity and « Débloquer », which the app draws from blocked, not from an action. They
            // can still report: a member often blocks first.
            if (blocked) {
                return reported ? List.of() : List.of(MemberAction.REPORT);
            }

            var actions = new ArrayList<MemberAction>();

            switch (identity.relation()) {
                case FOLLOWING -> actions.add(MemberAction.UNFOLLOW);
                case REQUESTED -> actions.add(MemberAction.CANCEL_REQUEST);
                case NONE -> actions.add(privateProfile ? MemberAction.REQUEST_FOLLOW : MemberAction.FOLLOW);
                default -> { }
            }

            actions.add(MemberAction.BLOCK);
            actions.add(muted ? MemberAction.UNMUTE : MemberAction.MUTE);

            if (!reported) {
                actions.add(MemberAction.REPORT);
            }

            return actions;
        }
    }
}
