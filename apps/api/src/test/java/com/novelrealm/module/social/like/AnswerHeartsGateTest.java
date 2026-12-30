package com.novelrealm.module.social.like;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

/** The heart emoji put on the comments of a post become hearts once, however often the migration runs. */
class AnswerHeartsGateTest extends SocialFeedControllerFixtureTest {

    private static final Path MIGRATION = Path.of("../../db/migrations/2026-12-29_55_answer_hearts.sql");
    private static final String SCHEMA_BEFORE_IT = """
            CREATE OR REPLACE FUNCTION social_comment_contributors(n social_notice) RETURNS SETOF bigint
            LANGUAGE sql STABLE AS $$ SELECT user_id FROM comment_reaction WHERE source_id = n.reply_id $$
            """;
    private static final String HEART = "\u2764\uFE0F";
    private static final String BARE_HEART = "\u2764";
    private static final String FIRE = "\uD83D\uDD25";

    @Autowired private JdbcTemplate scripts;

    private Member third;
    private String post;
    private long comment;

    @BeforeEach
    void goBackBeforeTheHearts() throws Exception {
        third = member("Third", "third@example.test");
        post = POSTS + "/" + publish(author, "post", Map.of("text", "Hello"), 201).get("id").asLong();
        comment = commentOnce("First");
        scripts.execute(SCHEMA_BEFORE_IT);
    }

    @AfterEach
    void restoreNoticeExcerpts() throws IOException {
        play();
        scripts.execute(Files.readString(MIGRATION.resolveSibling("2026-12-30_56_quote_prints.sql")));
    }

    private void play() throws IOException {
        scripts.execute(Files.readString(MIGRATION));
    }

    @Test
    void aHeartEmojiGivesOneHeartToItsAuthorAndTheVotesAndEmojiStay() throws Exception {
        react(viewer, HEART, 2);
        react(viewer, BARE_HEART, 1);
        react(viewer, FIRE, 3);
        react(neighbor, HEART, 1);
        react(third, FIRE, 1);
        call(neighbor, "PUT", "/api/social/comments/" + comment + "/vote", Map.of("value", -1), 200);

        play();
        play();

        assertThat(votes()).containsExactlyInAnyOrder(Map.entry(viewer.id(), 1), Map.entry(neighbor.id(), -1));
        assertThat(jdbc.sql("SELECT created_at::date FROM comment_vote WHERE user_id = ?").param(viewer.id())
                .query(LocalDate.class).single()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(jdbc.sql("SELECT count(*) FROM comment_reaction WHERE source_id = ? AND source_kind = 'POST_COMMENT'")
                .param(comment).query(Integer.class).single()).isEqualTo(5);
        assertThat(get(third, "/api/social/comments/" + comment + "/likes").at("/content/0/userId").asLong()).isEqualTo(viewer.id());
        assertThat(get(author, INBOX).get("items")).isEmpty();
    }

    @Test
    void aHeartTakenBackSinceTheMigrationDoesNotComeBackWithASecondRun() throws Exception {
        react(viewer, HEART, 1);
        play();
        call(viewer, "PUT", "/api/social/comments/" + comment + "/vote", Map.of("value", 1, "active", false), 200);

        play();

        assertThat(votes()).isEmpty();
    }

    @Test
    void theLineOfAnOldReactionNamesItsHeartsAndLeavesTheInboxWithoutAny() throws Exception {
        long other = commentOnce("Second");
        react(viewer, HEART, 1);
        react(neighbor, FIRE, 2);
        announce(comment, neighbor);
        jdbc.sql("""
                INSERT INTO comment_reaction(source_kind, source_id, user_id, emoji, created_at)
                VALUES ('POST_COMMENT', ?, ?, ?, now())
                """).params(other, neighbor.id(), FIRE).update();
        announce(other, neighbor);

        play();

        var lines = get(author, INBOX).get("items");
        assertThat(lines).hasSize(1);
        assertThat(lines.at("/0/replyId").asLong()).isEqualTo(comment);
        assertThat(lines.at("/0/actorId").asLong()).isEqualTo(viewer.id());
        assertThat(lines.at("/0/eventCount").asInt()).isOne();
    }

    private long commentOnce(String body) throws Exception {
        return call(author, "POST", post + "/comments", Map.of("body", body), 201).get("id").asLong();
    }

    private void react(Member member, String emoji, int day) {
        jdbc.sql("""
                INSERT INTO comment_reaction(source_kind, source_id, user_id, emoji, created_at)
                VALUES ('POST_COMMENT', ?, ?, ?, ?)
                """).params(comment, member.id(), emoji, LocalDate.of(2026, 12, day).atStartOfDay()).update();
    }

    private void announce(long answer, Member reactor) {
        jdbc.sql("""
                INSERT INTO social_notice(user_id, actor_id, post_id, reply_id, kind)
                SELECT author_id, ?, post_id, id, 'POST_COMMENT_REACTION' FROM social_reply WHERE id = ?
                """).params(reactor.id(), answer).update();
    }

    private List<Map.Entry<Long, Integer>> votes() {
        return jdbc.sql("SELECT user_id, value FROM comment_vote WHERE source_kind = 'POST_COMMENT' AND source_id = ?")
                .param(comment).query((row, index) -> Map.entry(row.getLong(1), row.getInt(2))).list();
    }
}
