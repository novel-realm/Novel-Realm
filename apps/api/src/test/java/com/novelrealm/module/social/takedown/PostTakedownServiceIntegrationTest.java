package com.novelrealm.module.social.takedown;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.platform.web.ApiException;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class PostTakedownServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private PostTakedownService takedowns;

    private Rows rows;
    private long author;
    private long reader;
    private long novel;
    private long post;

    @BeforeEach
    void publish() {
        rows = new Rows(jdbc);
        author = rows.member("Author", 30);
        reader = rows.member("Reader", 30);
        novel = rows.novel("Lantern City", "chikari", 5);
        post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, body) VALUES (?, 'NOTE', ?, ?, 'He dies') RETURNING id
                """).params(author, novel, rows.chapter(novel, 1)).query(Long.class).single();
    }

    @Test
    void aHiddenPostIsReadByItsAuthorAloneUntilItIsRestored() {
        assertThat(takedowns.hide(post)).isTrue();

        assertThat(listedTo(reader)).isFalse();
        assertThat(listedTo(author)).isTrue();
        assertThat(takedowns.hide(post)).as("nothing left to hide").isFalse();

        takedowns.restore(post);

        assertThat(listedTo(reader)).isTrue();
    }

    @Test
    void aPostItsAuthorWithdrewHasNothingToHide() {
        jdbc.sql("UPDATE social_post SET deleted_at = now(), body = NULL WHERE id = ?").param(post).update();

        assertThat(takedowns.hide(post)).isFalse();
    }

    @Test
    void anAnchorMovesToAChapterOfTheSameEditionAndBack() {
        long first = rows.chapter(novel, 1);
        long other = jdbc.sql("""
                INSERT INTO novel_editions(novel_id, source, address, language) VALUES (?, 'other', '/n', 'en') RETURNING id
                """).param(novel).query(Long.class).single();
        long fourth = rows.chapter(novel, 4);
        jdbc.sql("""
                INSERT INTO chapters(novel_id, edition_id, chapter_number, title, address, created_at) VALUES (?, ?, 4, 'Four', '/4', now())
                """).params(novel, other).update();

        PostAnchorProjection former = takedowns.anchor(post, 4);

        assertThat(former).isEqualTo(new PostAnchorProjection(novel, first));
        assertThat(anchor()).isEqualTo(new PostAnchorProjection(novel, fourth));

        takedowns.restoreAnchor(post, former);

        assertThat(anchor()).isEqualTo(former);
    }

    @Test
    void aPostWithoutAnAnchorGetsItsEmptyOneBack() {
        jdbc.sql("UPDATE social_post SET novel_id = NULL, chapter_id = NULL WHERE id = ?").param(post).update();

        PostAnchorProjection former = takedowns.anchorOn(post, rows.chapter(novel, 2));
        takedowns.restoreAnchor(post, former);

        assertThat(anchor()).isEqualTo(new PostAnchorProjection(null, null));
    }

    @Test
    void aChapterTheNovelDoesNotHaveIsRefused() {
        assertThatThrownBy(() -> takedowns.anchor(post, 6)).isInstanceOfSatisfying(ApiException.class,
                refusal -> assertThat(refusal.code()).isEqualTo(SocialErrorKind.CHAPTER_NOT_IN_POST_NOVEL));
    }

    private PostAnchorProjection anchor() {
        return jdbc.sql("SELECT novel_id, chapter_id FROM social_post WHERE id = ?").param(post)
                .query(PostAnchorProjection.class).single();
    }

    private boolean listedTo(long viewer) {
        return jdbc.sql("SELECT social_post_listed(?, p) FROM social_post p WHERE id = ?").params(viewer, post)
                .query(Boolean.class).single();
    }
}
