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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.messaging.delivery.DirectActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;
import com.novelrealm.platform.stream.InboxClient;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class SocialInboxServiceIntegrationTest {

    private static final String INBOX = "/api/social/notifications";

    @Autowired private SocialNoticeListener listener;
    @Autowired private PostCommentNoticeListener comments;
    @Autowired private SocialInboxService social;
    @Autowired private SocialReceiptService receipts;
    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private long reader;
    private String readerEmail;
    private InboxRequest request;
    private long neighbour;
    private long opener;
    private long novel;
    private long chapter;

    @BeforeEach
    void prepare() {
        readerEmail = "reader" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        reader = member(readerEmail);
        request = new InboxRequest(readerEmail, InboxClient.CURRENT);
        neighbour = member("voisin" + UUID.randomUUID().toString().substring(0, 8) + "@example.test");
        opener = member("opener" + UUID.randomUUID().toString().substring(0, 8) + "@example.test");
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
        jdbc.sql("DELETE FROM social_reply WHERE post_id IN (SELECT id FROM social_post WHERE novel_id = ?)")
                .param(novel).update();
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(reader, neighbour, opener)).update();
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

        var alerts = social.alerts(request, 0, 20);

        assertThat(alerts).extracting(row -> row.kind()).containsExactly("MENTION", "MENTION");
        var key = alerts.getFirst().id();
        mvc.perform(put(INBOX + "/" + key + "/read").with(user(readerEmail))).andExpect(status().isNoContent());
        mvc.perform(put(INBOX + "/" + key + "/unread").with(user(readerEmail))).andExpect(status().isNoContent());
        assertThat(inbox().get("unreadCount").asLong()).isEqualTo(2);
        assertThat(social.alerts(request, 0, 20)).containsExactly(alerts.getLast());
        assertThat(social.active(request, List.of(key, alerts.getLast().id()))).containsExactly(alerts.getLast().id());
        assertThat(social.target(request, key).read()).isFalse();
        jdbc.sql("DELETE FROM social_follow WHERE follower_id = ?").param(neighbour).update();
        jdbc.sql("UPDATE social_follow_alert SET sent_at = now() - interval '25 hours' WHERE user_id = ?").param(reader).update();
        follow();
        var latest = social.alerts(request, alerts.getLast().seq(), 20);
        assertThat(latest).extracting(row -> row.kind()).containsExactly("NEW_FOLLOWER");
        mvc.perform(put(INBOX + "/read").param("keys", key, latest.getFirst().id()).with(user(readerEmail)))
                .andExpect(status().isNoContent());
        assertThat(social.unreadCount(reader, InboxClient.CURRENT)).isOne();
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
        comments.reply(new ReplyPostedEvent(reader, MessagePostedEvent.post(reply, neighbour, post, "Reply")));
        listener.postChanged(new PostActivityEvent(reader, neighbour, post));
        listener.postChanged(new PostActivityEvent(reader, reader, post));

        var alerts = social.alerts(request, 0, 20);

        assertThat(alerts).extracting(row -> row.kind()).containsExactly("POST_REPLY", "POST_LIKE");
        assertThat(alerts).allMatch(row -> Long.valueOf(post).equals(row.postId()));
        jdbc.sql("DELETE FROM social_reaction WHERE post_id = ?").param(post).update();
        assertThat(social.alerts(request, 0, 20)).containsExactly(alerts.getFirst());
        receipts.readTarget(request, "POST", post);
        assertThat(social.unreadCount(reader, InboxClient.CURRENT)).isZero();
        receipts.read(request, alerts.getFirst().id(), false);
        assertThat(social.unreadCount(reader, InboxClient.CURRENT)).isOne();
        receipts.readTarget(request, "POST", post);
        assertThat(social.unreadCount(reader, InboxClient.CURRENT)).isZero();
    }

    @Test
    void aPostReplyNamesItselfAndShowsHowItBegins() throws Exception {
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Hello') RETURNING id")
                .param(reader).query(Long.class).single();
        long reply = jdbc.sql("INSERT INTO social_reply(author_id, post_id, body) VALUES (?, ?, ?) RETURNING id")
                .params(neighbour, post, "a".repeat(201)).query(Long.class).single();
        comments.reply(new ReplyPostedEvent(reader, MessagePostedEvent.post(reply, neighbour, post, "Reply")));
        listener.postChanged(new PostActivityEvent(reader, neighbour, post));
        jdbc.sql("INSERT INTO social_reaction(post_id, user_id) VALUES (?, ?)").params(post, neighbour).update();

        var notice = inbox().at("/items/0");
        var target = social.target(request, notice.get("id").asString());

        assertThat(notice.get("kind").asString()).isEqualTo("POST_REPLY");
        assertThat(notice.get("replyId").asLong()).isEqualTo(reply);
        assertThat(notice.get("messageId").isNull()).isTrue();
        assertThat(notice.get("excerpt").asString()).isEqualTo("a".repeat(199) + "…");
        assertThat(target.replyId()).isEqualTo(reply);
    }

    @Test
    void aReactionToADirectMessageNamesTheMessage() {
        long conversation = jdbc.sql("INSERT INTO dm_conversation(direct_low, direct_high) VALUES (?, ?) RETURNING id")
                .params(reader, neighbour).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(conversation, reader, conversation, neighbour).update();
        long message = jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body)
                VALUES (?, ?, gen_random_uuid(), repeat('a', 64), 'TEXT', 'Hello') RETURNING id
                """).params(conversation, reader).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_reaction(message_id, user_id, emoji) VALUES (?, ?, '👍')").params(message, neighbour).update();
        listener.directChanged(new DirectActivityEvent(reader, neighbour, conversation, message));

        var notice = social.alerts(request, 0, 20).getFirst();

        assertThat(notice.kind()).isEqualTo("DM_REACTION");
        assertThat(notice.conversationId()).isEqualTo(conversation);
        assertThat(notice.messageId()).isEqualTo(message);
        assertThat(notice.excerpt()).isNull();
    }

    @Test
    void theInboxAlertsAndBellRecheckTheSavedBookAndTheLiveMarkBeforeQuotingAReply() throws Exception {
        long root = passageComment(reader, null, true);
        long reply = passageComment(neighbour, root, false);
        notice("COMMENT_REPLY", "PASSAGE_COMMENT", reply, 3, "The ending");
        var rows = new MemberRows(jdbc);
        rows.library(reader, rows.edition(novel));

        var row = inbox().at("/items/0");
        String id = row.get("id").asString();
        assertThat(row.get("excerpt").isNull()).isTrue();
        assertThat(row.at("/chapterRef/title").asString()).isEmpty();
        assertThat(bell("").at("/content/0/excerpt").isNull()).isTrue();
        assertThat(social.alerts(request, 0, 20).getFirst().excerpt()).isNull();
        assertThat(social.target(request, id).excerpt()).isNull();

        rows.read(reader, chapter);
        assertThat(social.target(request, id).excerpt()).isNull();
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = false WHERE id = ?").param(root).update();

        assertThat(social.target(request, id).excerpt()).isEqualTo("The ending");
        jdbc.sql("UPDATE passage_annotation SET moderator_spoiler = true WHERE id = ?").param(reply).update();

        assertThat(social.target(request, id).excerpt()).isNull();
        assertThat(social.alerts(request, 0, 20).getFirst().excerpt()).isNull();
        assertThat(bell("").at("/content/0/chapterRef/title").asString()).isEmpty();
        assertThat(inbox().at("/items/0/excerpt").isNull()).isTrue();
    }

    @Test
    void aPostReplyFollowsTheLinkedChapterWithoutQuotingOrInheritingTheRoot() throws Exception {
        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, body, novel_id, chapter_id, is_spoiler)
                VALUES (?, 'NOTE', 'Marked root', ?, ?, true) RETURNING id
                """).params(reader, novel, chapter).query(Long.class).single();
        long reply = jdbc.sql("INSERT INTO social_reply(author_id, post_id, body) VALUES (?, ?, ?) RETURNING id")
                .params(neighbour, post, "An answer").query(Long.class).single();
        comments.reply(new ReplyPostedEvent(reader, MessagePostedEvent.post(reply, neighbour, post, "Reply")));
        readPrologue();

        assertThat(inbox().at("/items/0/excerpt").isNull()).isTrue();
        new MemberRows(jdbc).read(reader, chapter);

        assertThat(inbox().at("/items/0/excerpt").asString()).isEqualTo("An answer");
        assertThat(inbox().toString()).doesNotContain("Marked root");
    }

    private JsonNode bell(String query) throws Exception {
        String body = mvc.perform(get("/api/notifications" + query).with(user(readerEmail))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(body);
    }

    @Test
    void aChapterBeyondTheReadersProgressHidesTheTextButKeepsThePlaceOfThePassage() throws Exception {
        long passage = passageComment(neighbour, null, false);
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
        assertThat(items.get(0).at("/chapterRef/title").asString()).isEmpty();
        assertThat(items.get(1).get("excerpt").asString()).isEqualTo("Quel chapitre");
    }

    @Test
    void aNovelNotStartedShowsTheTextUnlessItsMessageIsMarkedAsASpoiler() throws Exception {
        mention("CHAPTER_COMMENT", chapterComment(false), null, "Quel chapitre");
        mention("CHAPTER_COMMENT", chapterComment(true), null, "Le traître est le capitaine");

        JsonNode items = inbox().get("items");

        assertThat(items.get(0).get("excerpt").isNull()).isTrue();
        assertThat(items.get(0).at("/chapterRef/title").asString()).isEmpty();
        assertThat(items.get(1).at("/chapterRef/title").asString()).isEqualTo("Title");
        assertThat(items.get(1).get("excerpt").asString()).isEqualTo("Quel chapitre");
    }

    @Test
    void neitherBellQuotesAnAnswerUnderAMarkedComment() throws Exception {
        long root = passageComment(opener, null, true);
        mention("PASSAGE_COMMENT", passageComment(neighbour, root, false), 3, "Le capitaine meurt");

        assertThat(inbox().at("/items/0/excerpt").isNull()).isTrue();
        assertThat(bell("").at("/content/0/excerpt").isNull()).isTrue();
        assertThat(social.alerts(request, 0, 20).getFirst().excerpt()).isNull();

        jdbc.sql("UPDATE passage_annotation SET is_spoiler = false WHERE id = ?").param(root).update();

        assertThat(inbox().at("/items/0/excerpt").asString()).isEqualTo("Le capitaine meurt");
        assertThat(bell("").at("/content/0/excerpt").asString()).isEqualTo("Le capitaine meurt");
    }

    /** Who restricts whom: the reader the opener of the thread, or the opener the reader, who mutes for himself alone. */
    @ParameterizedTest
    @CsvSource({"MUTE,true,0", "BLOCK,true,0", "BLOCK,false,0", "MUTE,false,3"})
    void aThreadThatLeavesTheDiscussionLeavesTheBellWithEveryLineAboutIt(String kind, boolean byReader, int lines)
            throws Exception {
        long root = passageComment(opener, null, false);
        long own = passageComment(reader, root, false);
        mention("PASSAGE_COMMENT", passageComment(neighbour, root, false), 3, "Come and see");
        notice("COMMENT_REPLY", "PASSAGE_COMMENT", passageComment(neighbour, root, false), 3, "I agree");
        reaction("PASSAGE_COMMENT", own, neighbour);
        assertThat(inbox().get("unreadCount").asLong()).isEqualTo(3);
        long owner = byReader ? reader : opener;
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, ?)")
                .params(owner, byReader ? opener : reader, kind).update();

        assertThat(inbox().get("items").size()).isEqualTo(lines);
        assertThat(inbox().get("unreadCount").asLong()).isEqualTo(lines);
        assertThat(social.alerts(request, 0, 20)).hasSize(lines);
        assertThat(bell("").get("content").size()).isEqualTo(lines);

        jdbc.sql("DELETE FROM social_restriction WHERE owner_id = ?").param(owner).update();
        assertThat(inbox().get("unreadCount").asLong()).isEqualTo(3);
    }

    @Test
    void theThreadOfAMemberWhoLeftKeepsItsLines() throws Exception {
        long root = passageComment(opener, null, false);
        mention("PASSAGE_COMMENT", passageComment(neighbour, root, false), 3, "Come and see");
        leave(opener);

        assertThat(inbox().get("unreadCount").asLong()).isOne();
    }

    /** The reader blocks or mutes the neighbour, or the neighbour blocks the reader; a mute hides nothing from its target. */
    @ParameterizedTest
    @CsvSource({"MUTE,true,1", "BLOCK,true,1", "BLOCK,false,1", "MUTE,false,2"})
    void aReactorTheReaderNoLongerSeesLeavesTheOthersInTheirLine(String kind, boolean byReader, int people)
            throws Exception {
        long own = passageComment(reader, null, false);
        long line = reaction("PASSAGE_COMMENT", own, opener);
        join(line, "PASSAGE_COMMENT", own, neighbour);
        jdbc.sql("UPDATE notification SET actor_id = ? WHERE id = ?").params(neighbour, line).update();
        assertThat(inbox().at("/items/0/eventCount").asInt()).isEqualTo(2);
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, ?)")
                .params(byReader ? reader : neighbour, byReader ? neighbour : reader, kind).update();

        long named = people == 1 ? opener : neighbour;
        assertThat(List.of(inbox().at("/items/0"), bell("").at("/content/0"))).allSatisfy(row -> {
            assertThat(row.get("eventCount").asInt()).isEqualTo(people);
            assertThat(row.get("actorId").asLong()).isEqualTo(named);
        });

        assertThat(inbox().get("unreadCount").asLong()).isOne();
    }

    @Test
    void aReactorWhoLeftIsNeitherNamedNorCounted() throws Exception {
        long own = passageComment(reader, null, false);
        long line = reaction("PASSAGE_COMMENT", own, opener);
        join(line, "PASSAGE_COMMENT", own, neighbour);
        leave(opener);

        assertThat(inbox().at("/items/0/eventCount").asInt()).isOne();
        assertThat(inbox().at("/items/0/actorId").asLong()).isEqualTo(neighbour);
        leave(neighbour);
        assertThat(inbox().get("items").size()).isZero();
    }

    @Test
    void aReactionShowsTheReadersOwnMessageBeyondTheirProgress() throws Exception {
        long own = jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                VALUES (?, ?, 'Mon message', true, now(), now()) RETURNING id
                """).params(chapter, reader).query(Long.class).single();
        reaction("CHAPTER_COMMENT", own, neighbour);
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

        JsonNode line = JsonMapper.shared().readTree(body).at("/content/0");
        assertThat(line.get("excerpt").isNull()).isTrue();
        assertThat(line.get("chapterTitle").isNull()).isTrue();
        assertThat(line.at("/chapterRef/address").asString()).isEqualTo("/c/1");
        assertThat(line.at("/chapterRef/title").asString()).isEmpty();
        assertThat(inbox().at("/items/0/chapterRef")).isEqualTo(line.get("chapterRef"));
    }

    @Test
    void aGroupOfReactionsGrownTodayIsDatedByItsLatestReaction() throws Exception {
        long line = reaction("CHAPTER_COMMENT", chapterComment(false), opener);
        jdbc.sql("UPDATE notification SET created_at = now() AT TIME ZONE 'UTC' - interval '3 days' WHERE id = ?")
                .param(line).update();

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

    private long passageComment(long author, @Nullable Long root, boolean spoiler) {
        return jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, parent_id, is_spoiler, block_index, text_hash, start_offset,
                    end_offset, kind, body, is_private, created_at)
                VALUES (?, ?, ?, ?, 3, 'hash', 0, 4, 'COMMENT', 'Body', false, now()) RETURNING id
                """).param(chapter).param(author).param(root).param(spoiler).query(Long.class).single();
    }

    private void leave(long member) {
        jdbc.sql("""
                UPDATE users SET pseudo = 'Deleted account', email = NULL, provider = NULL, language = NULL, deleted_at = now()
                WHERE id = ?
                """).param(member).update();
    }

    private void mention(String kind, long comment, @Nullable Integer block, String excerpt) {
        notice("MENTION", kind, comment, block, excerpt);
    }

    private long notice(String type, String kind, long comment, @Nullable Integer block, String excerpt) {
        return jdbc.sql("""
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, comment_kind, comment_id, block_index, excerpt,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now(), now()) RETURNING id
                """).params(reader, neighbour, type, novel, chapter, kind, comment).param(block).param(excerpt)
                .query(Long.class).single();
    }

    private long reaction(String kind, long comment, long reactor) {
        long line = notice("REACTION", kind, comment, 3, "Mon message");
        join(line, kind, comment, reactor);

        return line;
    }

    private void join(long line, String kind, long comment, long reactor) {
        jdbc.sql("""
                INSERT INTO comment_reaction(source_kind, source_id, user_id, emoji, created_at, notice_id)
                VALUES (?, ?, ?, '🔥', now(), ?)
                """).params(kind, comment, reactor, line).update();
    }

    private JsonNode inbox() throws Exception {
        String body = mvc.perform(get(INBOX).with(user(readerEmail))).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(body);
    }
}
