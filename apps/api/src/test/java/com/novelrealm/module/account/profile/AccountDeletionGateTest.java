package com.novelrealm.module.account.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.user.UserNotFoundException;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@Transactional
class AccountDeletionGateTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private ProfileService profiles;
    @Autowired private UserDirectoryService directory;

    @Test
    void theLibraryAndDevicesDisappearWhileTheCatalogueRemainsWithoutAttribution() {
        String email = UUID.randomUUID() + "@deletion.test";
        long member = jdbc.sql("""
                INSERT INTO users(pseudo, email, password, bio, language, avatar_url, banner_url, created_at, updated_at)
                VALUES ('Author', ?, 'private', 'private', 'fr', '/a', '/b', now(), now()) RETURNING id
                """).param(email).query(Long.class).single();
        long work = jdbc.sql("""
                INSERT INTO novels(title, author, created_at, updated_at)
                VALUES ('A book', 'Writer', now(), now()) RETURNING id
                """).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO novel_editions(novel_id, source, address, language, reported_by)
                VALUES (?, 'test', ?, 'fr', ?)
                """).params(work, email, member).update();
        storeLibrary(member);

        profiles.deleteAccount(email);

        assertThat(jdbc.sql("""
                SELECT deleted_at IS NOT NULL AND email IS NULL AND password IS NULL AND provider IS NULL
                    AND pseudo = 'Deleted account' AND bio IS NULL AND language IS NULL
                    AND avatar_url IS NULL AND banner_url IS NULL FROM users WHERE id = ?
                """).param(member).query(Boolean.class).single()).isTrue();
        assertThat(directory.requireCard(member).deleted()).isTrue();
        assertThat(jdbc.sql("SELECT reported_by IS NULL FROM novel_editions WHERE novel_id = ?")
                .param(work).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("""
                SELECT user_id FROM member_novel WHERE user_id = :member
                UNION ALL SELECT user_id FROM member_preference WHERE user_id = :member
                UNION ALL SELECT user_id FROM member_sync_state WHERE user_id = :member
                UNION ALL SELECT user_id FROM sync_batch WHERE user_id = :member
                UNION ALL SELECT user_id FROM sync_device WHERE user_id = :member
                """).param("member", member).query(Long.class).list()).isEmpty();
        assertThatThrownBy(() -> directory.lockWriter(member)).isInstanceOf(UserNotFoundException.class);
    }

    private void storeLibrary(long member) {
        jdbc.sql("INSERT INTO member_sync_state(user_id) VALUES (?)").param(member).update();
        jdbc.sql("INSERT INTO sync_device(user_id, device_id, last_batch_id) VALUES (?, gen_random_uuid(), gen_random_uuid())").param(member).update();
        jdbc.sql("INSERT INTO sync_batch(user_id, batch_id, device_id) VALUES (?, gen_random_uuid(), gen_random_uuid())")
                .param(member).update();
        jdbc.sql("""
                INSERT INTO member_novel(user_id, source, address, title, notes, seq)
                VALUES (?, 'test', 'book', 'A book', 'private', 1)
                """).param(member).update();
        jdbc.sql("""
                INSERT INTO member_preference(user_id, key, value, changed_at, seq)
                VALUES (?, 'theme', 'true', 1, 2)
                """).param(member).update();
    }

    /** A new reference needs a decision about its lifetime now that the author row remains. */
    @Test
    void everyDirectReferenceToAnAccountHasADeletionPolicy() {
        var references = jdbc.sql("""
                SELECT c.conrelid::regclass::text || '.' || a.attname
                FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
                WHERE c.contype = 'f' AND c.confrelid = 'users'::regclass
                """).query(String.class).list();

        assertThat(references).containsExactlyInAnyOrder(
                "novel_editions.reported_by", "work_merge.merged_by", "chapters.reported_by",
                "review.user_id", "chapter_comment.user_id", "passage_annotation.user_id",
                "card_style.owner_id", "quote_print.owner_id",
                "comment_mention.mentioned_user_id", "comment_reaction.user_id", "comment_vote.user_id",
                "gif_favorite.user_id", "notification.user_id", "notification.actor_id", "push_device.user_id",
                "social_preference.user_id", "social_showcase.user_id", "social_follow.follower_id",
                "social_follow.followed_id", "social_restriction.owner_id", "social_restriction.member_id",
                "social_post.author_id", "social_media.owner_id", "social_hidden_post.owner_id",
                "creation_receipt.author_id",
                "social_post_receipt.author_id", "social_reaction.user_id", "social_reply.author_id",
                "social_report.reporter_id", "social_report.member_id", "social_notice.user_id",
                "social_follow_alert.user_id", "social_follow_alert.actor_id",
                "social_notice.actor_id", "social_suggestion_dismissal.user_id", "social_suggestion_dismissal.member_id",
                "social_retained_reader.author_id", "social_retained_reader.viewer_id", "dm_settings.user_id",
                "dm_conversation.direct_low", "dm_conversation.direct_high", "dm_conversation.first_sender",
                "dm_member.user_id", "dm_hidden.user_id", "dm_reaction.user_id", "dm_mention.user_id",
                "community_usage.user_id", "member_sync_state.user_id", "sync_batch.user_id", "sync_device.user_id",
                "member_novel.user_id", "member_category.user_id", "member_history_clear.user_id",
                "member_preference.user_id", "member_cover.user_id",
                "member_suspension.user_id", "moderation_action.member_id", "moderation_action.admin_id");
    }
}
