package com.novelrealm.module.passage.takedown;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.supervision.SuspendedMemberGateTest.MemberApi;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@Transactional
class PassageCommentTakedownServiceIntegrationTest {

    private static final String HASH = BlockHashes.of("The opening line");

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private PassageCommentTakedownService takedowns;

    private MemberApi api;
    private long author;
    private long reader;
    private String passage;
    private long comment;

    @BeforeEach
    void comment() throws Exception {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        author = rows.member("Author", 30);
        reader = rows.member("Reader", 30);
        String passages = "/api/chapters/" + rows.chapter(rows.novel("Lantern City", "chikari", 1), 1) + "/passages/";
        passage = passages + "0/comments?hash=" + HASH;
        api.acceptTerms(author);
        comment = api.call(author, "POST", passages + "comments", """
                {"blockIndex": 0, "textHash": "%s", "body": "Shut up", "mentionedUserIds": []}
                """.formatted(HASH)).json().get("id").asLong();
        api.call(reader, "PUT", "/api/passages/comments/" + comment + "/reactions", "{\"emoji\": \"🔥\"}");
    }

    @Test
    void aHiddenCommentLeavesThePassageAndTheBellUntilItIsRestored() throws Exception {
        var before = api.get(reader, passage);
        assertThat(before.toString()).contains("Shut up");
        assertThat(unread()).isOne();

        assertThat(takedowns.hide(comment)).isTrue();

        assertThat(api.get(reader, passage).toString()).doesNotContain("Shut up");
        assertThat(unread()).isZero();
        assertThat(takedowns.hide(comment)).as("nothing left to hide").isFalse();

        takedowns.restore(comment);

        assertThat(api.get(reader, passage)).isEqualTo(before);
        assertThat(unread()).isOne();
    }

    @Test
    void whatItsAuthorWithdrawsWhileHiddenNeverComesBack() throws Exception {
        takedowns.hide(comment);

        assertThat(api.call(author, "DELETE", "/api/passages/annotations/" + comment, null).status()).isEqualTo(204);
        takedowns.restore(comment);

        assertThat(jdbc.sql("SELECT body = '' AND deleted_at IS NOT NULL AND hidden_at IS NULL FROM passage_annotation WHERE id = ?")
                .param(comment).query(Boolean.class).single()).isTrue();
    }

    @Test
    void aPrivateQuoteIsNoComment() {
        long quote = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind,
                    quoted_text, created_at)
                SELECT chapter_id, user_id, 0, text_hash, 0, 5, 'QUOTE', 'Words', now() FROM passage_annotation WHERE id = ?
                RETURNING id
                """).param(comment).query(Long.class).single();

        assertThat(takedowns.hide(quote)).isFalse();
        assertThat(takedowns.markSpoiler(quote, true)).isFalse();
        assertThat(takedowns.markSpoiler(comment, true)).isTrue();
    }

    private long unread() throws Exception {
        return api.get(author, "/api/social/notifications/unread-count").get("count").asLong();
    }
}
