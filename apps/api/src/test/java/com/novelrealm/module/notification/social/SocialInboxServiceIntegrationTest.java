package com.novelrealm.module.notification.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class SocialInboxServiceIntegrationTest {

    private static final String INBOX = "/api/social/notifications";

    @Autowired private SocialNoticeListener listener;
    @Autowired private SocialInboxService social;
    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private long reader;
    private String readerEmail;
    private long neighbour;
    private long novel;
    private long chapter;

    @BeforeEach
    void prepare() {
        readerEmail = "reader" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        reader = member(readerEmail);
        neighbour = member("voisin" + UUID.randomUUID().toString().substring(0, 8) + "@example.test");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Title', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(reader, neighbour)).update();
    }

    @Test
    void anEmptyBellCatchesUpOnTwentyOneUnreadMentionsWithoutReorderingTheInbox() throws Exception {
        for (int i = 0; i < 21; i++) {
            mention("CHAPTER_COMMENT", chapterComment(false), null, "Mention " + i);
        }

        var newest = bell("?unreadOnly=true").at("/content/0/seq").asLong();
        var first = bell("?unreadOnly=true&after=0");
        var cursor = first.at("/content/19/seq").asLong();
        var next = bell("?unreadOnly=true&after=" + cursor);

        assertThat(first.get("content").size()).isEqualTo(20);
        assertThat(first.at("/content/0/seq").asLong()).isLessThan(cursor);
        assertThat(next.get("content").size()).isOne();
        assertThat(next.at("/content/0/seq").asLong()).isEqualTo(newest);
        assertThat(bell("?after=0&size=1").at("/content/0/seq").asLong()).isEqualTo(newest);
    }

    @Test
    void twoRapidMentionsSurviveARepeatedFollowAndManualUnreadNeverRingsAgain() throws Exception {
        long first = follow();
        mention("CHAPTER_COMMENT", chapterComment(false), null, "First");
        jdbc.sql("DELETE FROM social_follow WHERE id = ?").param(first).update();
        follow();
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Second");

        var alerts = social.alerts(readerEmail, 0, 20);

        assertThat(alerts).extracting(row -> row.kind()).containsExactly("MENTION", "MENTION");
        var key = alerts.getFirst().id();
        mvc.perform(put(INBOX + "/" + key + "/read").with(user(readerEmail))).andExpect(status().isNoContent());
        mvc.perform(put(INBOX + "/" + key + "/unread").with(user(readerEmail))).andExpect(status().isNoContent());
        assertThat(inbox().get("unreadCount").asLong()).isEqualTo(2);
        assertThat(social.alerts(readerEmail, 0, 20)).containsExactly(alerts.getLast());
        assertThat(social.active(readerEmail, List.of(key, alerts.getLast().id()))).containsExactly(alerts.getLast().id());
        assertThat(social.target(readerEmail, key).read()).isFalse();
        jdbc.sql("DELETE FROM social_follow WHERE follower_id = ?").param(neighbour).update();
        jdbc.sql("UPDATE social_follow_alert SET sent_at = now() - interval '25 hours' WHERE user_id = ?").param(reader).update();
        follow();
        var latest = social.alerts(readerEmail, alerts.getLast().seq(), 20);
        assertThat(latest).extracting(row -> row.kind()).containsExactly("NEW_FOLLOWER");
        mvc.perform(put(INBOX + "/read").param("keys", key, latest.getFirst().id()).with(user(readerEmail)))
                .andExpect(status().isNoContent());
        assertThat(social.unreadCount(reader)).isOne();
    }

    private long follow() {
        long id = jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status) VALUES (?, ?, 'FOLLOWING') RETURNING id")
                .params(neighbour, reader).query(Long.class).single();
        listener.followChanged(new MemberFollowEvent(id, reader, neighbour, FollowNoticeKind.NEW_FOLLOWER));

        return id;
    }

    @Test
    void aPostReplyAndLikeShareThePostReceiptButNeverNotifyTheAuthorOfTheirOwnActions() {
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Hello') RETURNING id")
                .param(reader).query(Long.class).single();
        long reply = jdbc.sql("INSERT INTO social_reply(author_id, post_id, body) VALUES (?, ?, 'Reply') RETURNING id")
                .params(neighbour, post).query(Long.class).single();
        jdbc.sql("INSERT INTO social_reaction(post_id, user_id) VALUES (?, ?)").params(post, neighbour).update();
        listener.postChanged(new PostActivityEvent(reader, neighbour, post, reply));
        listener.postChanged(new PostActivityEvent(reader, neighbour, post, null));
        listener.postChanged(new PostActivityEvent(reader, reader, post, null));

        var alerts = social.alerts(readerEmail, 0, 20);

        assertThat(alerts).extracting(row -> row.kind()).containsExactly("POST_REPLY", "POST_LIKE");
        assertThat(alerts).allMatch(row -> Long.valueOf(post).equals(row.postId()));
        jdbc.sql("DELETE FROM social_reaction WHERE post_id = ?").param(post).update();
        assertThat(social.alerts(readerEmail, 0, 20)).containsExactly(alerts.getFirst());
        social.readTarget(readerEmail, "POST", post);
        assertThat(social.unreadCount(reader)).isZero();
        social.read(readerEmail, alerts.getFirst().id(), false);
        assertThat(social.unreadCount(reader)).isOne();
        social.readTarget(readerEmail, "POST", post);
        assertThat(social.unreadCount(reader)).isZero();
    }

    private JsonNode bell(String query) throws Exception {
        String body = mvc.perform(get("/api/notifications" + query).with(user(readerEmail))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(body);
    }

    @Test
    void aChapterBeyondTheReadersProgressHidesTheTextButKeepsThePlaceOfThePassage() throws Exception {
        long passage = passageComment();
        mention("PASSAGE_COMMENT", passage, 3, "Le phare s'effondre");
        readPrologue();

        JsonNode row = inbox().at("/items/0");

        assertThat(row.get("excerpt").isNull()).isTrue();
        assertThat(row.get("blockIndex").asInt()).isEqualTo(3);
        assertThat(row.get("commentId").asLong()).isEqualTo(passage);
    }

    @Test
    void aReadChapterShowsTheTextUnlessItsMessageIsMarkedAsASpoiler() throws Exception {
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Quel chapitre");
        mention("CHAPTER_COMMENT", chapterComment(true), null, "Le traître est le capitaine");
        new MemberRows(jdbc).read(reader, chapter);

        JsonNode items = inbox().get("items");

        assertThat(items.get(0).get("excerpt").isNull()).isTrue();
        assertThat(items.get(1).get("excerpt").asString()).isEqualTo("Quel chapitre");
    }

    @Test
    void aNovelNotStartedShowsTheTextUnlessItsMessageIsMarkedAsASpoiler() throws Exception {
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Quel chapitre");
        mention("CHAPTER_COMMENT", chapterComment(true), null, "Le traître est le capitaine");

        JsonNode items = inbox().get("items");

        assertThat(items.get(0).get("excerpt").isNull()).isTrue();
        assertThat(items.get(1).get("excerpt").asString()).isEqualTo("Quel chapitre");
    }

    @Test
    void aReactionShowsTheReadersOwnMessageBeyondTheirProgress() throws Exception {
        long own = jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                VALUES (?, ?, 'Mon message', true, now(), now()) RETURNING id
                """).params(chapter, reader).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, comment_kind, comment_id, excerpt,
                    created_at, updated_at)
                VALUES (?, ?, 'REACTION', ?, ?, 'CHAPTER_COMMENT', ?, 'Mon message', now(), now())
                """).params(reader, neighbour, novel, chapter, own).update();
        readPrologue();

        assertThat(inbox().at("/items/0/excerpt").asString()).isEqualTo("Mon message");
    }

    @Test
    void theInboxAndBellKeepTheMentionAndDropTheFormerAuthorsProfile() throws Exception {
        long comment = chapterComment(false);
        mention("CHAPTER_COMMENT", comment, null, "Still here");
        String email = jdbc.sql("SELECT email FROM users WHERE id = ?").param(neighbour).query(String.class).single();

        mvc.perform(delete("/api/users/me").with(user(email))).andExpect(status().isNoContent());

        String bell = mvc.perform(get("/api/notifications").with(user(readerEmail))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(List.of(inbox().at("/items/0"), JsonMapper.shared().readTree(bell).at("/content/0")))
                .allSatisfy(row -> {
                    assertThat(row.get("actorDeleted").asBoolean()).isTrue();
                    assertThat(row.get("actorId").isNull()).isTrue();
                    assertThat(row.get("actorPseudo").asString()).isEqualTo("Deleted account");
                    assertThat(row.get("commentId").asLong()).isEqualTo(comment);
                    assertThat(row.get("excerpt").asString()).isEqualTo("Still here");
                });
    }

    @Test
    void theBellWithholdsAMentionBeyondTheReadersProgressAsTheInboxDoes() throws Exception {
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Le phare s'effondre");
        readPrologue();

        String body = mvc.perform(get("/api/notifications").with(user(readerEmail))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JsonMapper.shared().readTree(body).at("/content/0/excerpt").isNull()).isTrue();
    }

    @Test
    void aGroupOfReactionsGrownTodayIsDatedByItsLatestReaction() throws Exception {
        jdbc.sql("""
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, comment_kind, comment_id,
                    event_count, created_at, updated_at)
                VALUES (?, ?, 'REACTION', ?, ?, 'CHAPTER_COMMENT', ?,
                    2, now() AT TIME ZONE 'UTC' - interval '3 days', now())
                """).params(reader, neighbour, novel, chapter, chapterComment(false)).update();

        Instant dated = Instant.parse(inbox().at("/items/0/createdAt").asString());

        assertThat(dated).isAfter(Instant.now().minus(1, ChronoUnit.HOURS));
    }

    @Test
    void aNoticeLocatesTheEditionOfItsChapterAndTheChapterInTheInboxAsInTheBell() throws Exception {
        jdbc.sql("UPDATE chapters SET address = '/chapter/1' WHERE id = ?").param(chapter).update();
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Quel chapitre");

        JsonNode notice = inbox().at("/items/0");
        String bell = mvc.perform(get("/api/notifications").with(user(readerEmail))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(notice.at("/novelRef/novelId").asLong()).isEqualTo(novel);
        assertThat(notice.at("/novelRef/address").asString()).isEqualTo("novel-" + novel);
        assertThat(notice.at("/chapterRef/chapterId").asLong()).isEqualTo(chapter);
        assertThat(notice.at("/chapterRef/address").asString()).isEqualTo("/chapter/1");
        assertThat(JsonMapper.shared().readTree(bell).at("/content/0/chapterRef")).isEqualTo(notice.get("chapterRef"));
        assertThat(JsonMapper.shared().readTree(bell).at("/content/0/novelRef")).isEqualTo(notice.get("novelRef"));
    }

    /** The reader starts the novel with a prologue before the chapter of the fixtures, which stays unread. */
    private void readPrologue() {
        long prologue = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 0, 'Prologue', now(), '/c/0'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        new MemberRows(jdbc).read(reader, prologue);
    }

    private long member(String email) {
        return jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(email.substring(0, email.indexOf('@')), email).query(Long.class).single();
    }

    private long chapterComment(boolean spoiler) {
        return jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                VALUES (?, ?, 'Body', ?, now(), now()) RETURNING id
                """).params(chapter, neighbour, spoiler).query(Long.class).single();
    }

    private long passageComment() {
        return jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, body,
                    is_private, created_at)
                VALUES (?, ?, 3, 'hash', 0, 4, 'COMMENT', 'Body', false, now()) RETURNING id
                """).params(chapter, neighbour).query(Long.class).single();
    }

    private void mention(String kind, long comment, @Nullable Integer block, String excerpt) {
        jdbc.sql("""
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, comment_kind, comment_id, block_index, excerpt,
                    created_at, updated_at)
                VALUES (?, ?, 'MENTION', ?, ?, ?, ?, ?, ?, now(), now())
                """).params(reader, neighbour, novel, chapter, kind, comment).param(block).param(excerpt).update();
    }

    private JsonNode inbox() throws Exception {
        String body = mvc.perform(get(INBOX).with(user(readerEmail))).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(body);
    }
}
