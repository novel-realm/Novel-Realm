package com.novelrealm.module.social.member;

import java.util.HashSet;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.member.SocialPreferencesResponse.SpoilerMode;

@Service
class SocialPreferencesService {

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;

    SocialPreferencesService(JdbcClient jdbc, SocialAccessService access, CommunityPolicyService policy,
            ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.access = access;
        this.policy = policy;
        this.events = events;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    SocialPreferencesResponse get(String email) {
        return preferences(access.viewer(email));
    }

    @Transactional
    SocialPreferencesResponse update(String email, SocialPreferencesRequest patch) {
        long owner = access.viewer(email);
        access.lockMembers(owner, owner);

        var previous = preferences(owner);

        if (patch.showsMoreThan(previous)) {
            policy.requireNotSuspended(owner);
        }

        // The casts give PostgreSQL the type of a null parameter, which IS NULL alone cannot infer.
        jdbc.sql("""
                INSERT INTO social_preference(user_id, private_profile, share_library, show_comments, show_stats, accent,
                    spoiler_mode)
                VALUES (:owner, coalesce(:private, false), coalesce(:share, false), coalesce(:comments, false),
                    coalesce(:stats, false), nullif(CAST(:accent AS varchar), ''), coalesce(CAST(:spoilers AS varchar), 'READING'))
                ON CONFLICT (user_id) DO UPDATE SET
                    private_profile = coalesce(:private, social_preference.private_profile),
                    share_library = coalesce(:share, social_preference.share_library),
                    show_comments = coalesce(:comments, social_preference.show_comments),
                    show_stats = coalesce(:stats, social_preference.show_stats),
                    accent = CASE WHEN CAST(:accent AS varchar) IS NULL THEN social_preference.accent
                        ELSE nullif(CAST(:accent AS varchar), '') END,
                    spoiler_mode = coalesce(CAST(:spoilers AS varchar), social_preference.spoiler_mode)
                """).param("owner", owner).param("private", patch.privateProfile()).param("share", patch.shareLibrary())
                .param("comments", patch.showComments()).param("stats", patch.showStats()).param("accent", patch.accent())
                .param("spoilers", patch.spoilers() == null ? null : patch.spoilers().name())
                .update();

        if (Boolean.FALSE.equals(patch.privateProfile())) {
            events.publishEvent(new ProfileOpenedEvent(owner));
        }

        if (patch.privateProfile() != null && patch.privateProfile() != previous.privateProfile()) {
            events.publishEvent(new PostActivityEvent.AudienceChanged(owner));
        }

        if (patch.sharedShelfIds() != null) {
            replaceShelves(owner, patch.sharedShelfIds());
        }

        if (patch.showcaseNovelIds() != null) {
            replaceShowcase(owner, patch.showcaseNovelIds());
        }

        return preferences(owner);
    }

    /** Only one of the owner's own published quotes can be pinned: anything else answers as a missing post. */
    @Transactional
    SocialPreferencesResponse pin(String email, long post) {
        long owner = access.viewer(email);
        access.lockMembers(owner, owner);
        policy.requireNotSuspended(owner);

        boolean own = jdbc.sql("SELECT EXISTS (SELECT 1 FROM social_post WHERE id = ? AND author_id = ? AND kind = 'QUOTE')")
                .params(post, owner).query(Boolean.class).single();

        if (!own) {
            throw SocialAccessService.unavailable();
        }

        jdbc.sql("""
                INSERT INTO social_preference(user_id, pinned_post_id) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET pinned_post_id = excluded.pinned_post_id
                """).params(owner, post).update();

        return preferences(owner);
    }

    @Transactional
    SocialPreferencesResponse unpin(String email) {
        long owner = access.viewer(email);
        access.lockMembers(owner, owner);
        jdbc.sql("UPDATE social_preference SET pinned_post_id = NULL WHERE user_id = ?").param(owner).update();

        return preferences(owner);
    }

    private SocialPreferencesResponse preferences(long owner) {
        var flags = jdbc.sql("""
                SELECT private_profile, share_library, show_comments, show_stats, accent, pinned_post_id, spoiler_mode
                FROM social_preference WHERE user_id = ?
                """).param(owner).query((r, i) -> new Flags(r.getBoolean(1), r.getBoolean(2), r.getBoolean(3),
                        r.getBoolean(4), r.getString(5), r.getObject(6, Long.class), SpoilerMode.valueOf(r.getString(7))))
                .optional().orElse(new Flags(false, false, false, false, null, null, SpoilerMode.READING));
        var shelves = jdbc.sql("SELECT shelf_id FROM social_shared_shelf WHERE user_id = ? ORDER BY shelf_id")
                .param(owner).query((r, i) -> r.getLong(1)).list();
        var novels = jdbc.sql("SELECT novel_id FROM social_showcase WHERE user_id = ? ORDER BY position")
                .param(owner).query((r, i) -> r.getLong(1)).list();

        return new SocialPreferencesResponse(flags.privateProfile(), flags.shareLibrary(), shelves, novels,
                flags.showComments(), flags.showStats(), flags.accent(), flags.pinnedPostId(), flags.spoilers());
    }

    private void replaceShelves(long owner, List<Long> ids) {
        jdbc.sql("DELETE FROM social_shared_shelf WHERE user_id = ?").param(owner).update();

        if (ids.isEmpty()) {
            return;
        }

        int inserted = jdbc.sql("""
                INSERT INTO social_shared_shelf(user_id, shelf_id)
                SELECT user_id, id FROM member_category WHERE user_id = :owner AND id IN (:ids) AND deleted_at IS NULL
                """).param("owner", owner).param("ids", ids).update();

        if (inserted != ids.size()) {
            throw SocialAccessService.invalid(SocialErrorKind.SHELVES_NOT_DISTINCT);
        }
    }

    private void replaceShowcase(long owner, List<Long> ids) {
        if (new HashSet<>(ids).size() != ids.size()) {
            throw SocialAccessService.invalid(SocialErrorKind.NOVELS_NOT_DISTINCT);
        }

        jdbc.sql("DELETE FROM social_showcase WHERE user_id = ?").param(owner).update();

        for (int i = 0; i < ids.size(); i++) {
            int inserted = jdbc.sql("""
                    INSERT INTO social_showcase(user_id, position, novel_id) SELECT ?, ?, id FROM novels WHERE id = ?
                    """).params(owner, i + 1, ids.get(i)).update();

            if (inserted == 0) {
                throw SocialAccessService.invalid(SocialErrorKind.NOVEL_UNAVAILABLE);
            }
        }
    }

    private record Flags(boolean privateProfile, boolean shareLibrary, boolean showComments, boolean showStats,
            @Nullable String accent, @Nullable Long pinnedPostId, SpoilerMode spoilers) {}
}
