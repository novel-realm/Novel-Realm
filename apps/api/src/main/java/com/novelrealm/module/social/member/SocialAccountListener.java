package com.novelrealm.module.social.member;

import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;

@Component
class SocialAccountListener {

    /** Keep approved readers of private publications before retiring the follow relationships. */
    private static final String RETAIN_READERS = """
            INSERT INTO social_retained_reader (author_id, viewer_id)
            SELECT f.followed_id, f.follower_id FROM social_follow f
            JOIN social_preference p ON p.user_id = f.followed_id
            JOIN users u ON u.id = f.follower_id
            WHERE f.followed_id = :user AND p.private_profile AND f.status = 'FOLLOWING' AND u.deleted_at IS NULL
            ORDER BY u.id FOR KEY SHARE OF u
            """;

    /** The private flag still protects publications even if the departing member had no approved followers. */
    private static final String RESET_PRIVATE_PROFILE = """
            UPDATE social_preference SET share_library = false, show_comments = false, show_stats = false,
                accent = NULL, pinned_post_id = NULL, terms_accepted_at = NULL, spoiler_mode = 'READING'
            WHERE user_id = :user AND private_profile
            """;

    private static final List<String> STEPS = List.of(
            RETAIN_READERS,
            "DELETE FROM community_usage WHERE user_id = :user",
            "DELETE FROM social_retained_reader WHERE viewer_id = :user",
            "DELETE FROM social_follow_alert WHERE user_id = :user OR actor_id = :user",
            "DELETE FROM social_notice WHERE user_id = :user OR actor_id = :user",
            "DELETE FROM social_follow WHERE follower_id = :user OR followed_id = :user",
            "DELETE FROM social_preference WHERE user_id = :user AND NOT private_profile",
            RESET_PRIVATE_PROFILE,
            "DELETE FROM social_showcase WHERE user_id = :user",
            "DELETE FROM social_suggestion_dismissal WHERE user_id = :user OR member_id = :user",
            "DELETE FROM social_post_receipt WHERE author_id = :user",
            "DELETE FROM social_media WHERE owner_id = :user AND post_id IS NULL",
            "DELETE FROM social_hidden_post WHERE owner_id = :user",
            "DELETE FROM social_restriction WHERE owner_id = :user AND kind = 'MUTE'");

    private final JdbcClient jdbc;

    SocialAccountListener(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        STEPS.forEach(step -> jdbc.sql(step).param("user", event.userId()).update());
    }
}
