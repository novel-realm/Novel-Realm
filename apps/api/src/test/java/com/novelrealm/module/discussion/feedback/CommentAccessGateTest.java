package com.novelrealm.module.discussion.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

/**
 * Who may act on a comment, played through the API on a real database, under a chapter and on a passage alike. Opener
 * opens a thread and Replier answers in it; Reader replies, reacts, votes, lists the reactions and reports on both
 * messages, whatever stands between Reader and Opener.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class CommentAccessGateTest {

    enum Restriction { NONE, READER_BLOCKS, OPENER_BLOCKS, READER_MUTES }

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String HASH = BlockHashes.of("The opening line");

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private Member opener;
    private Member replier;
    private Member reader;
    private long novel;
    private long chapter;

    @BeforeEach
    void openTheChapter() {
        opener = member("Opener");
        replier = member("Replier");
        reader = member("Reader");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Title', now(), '/c/1' FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    @ParameterizedTest
    @EnumSource(Restriction.class)
    void aBlockWithTheOpenerClosesTheWholeThreadOfAChapterAndAMuteClosesNothing(Restriction restriction) throws Exception {
        long root = chapterComment(opener, null);
        long reply = chapterComment(replier, root);
        impose(restriction);

        for (long message : new long[]{root, reply}) {
            gestures("/api/comments/" + message, restriction);
            call(reader, "POST", chapterComments(), Map.of("body", "Mine", "parentId", message),
                    allowed(restriction) ? 201 : 404);
            outlastTheFloodLimit();
        }

        reportsCloseTheThread("CHAPTER_COMMENT", "/api/comments/", root, reply, restriction);
    }

    @ParameterizedTest
    @EnumSource(Restriction.class)
    void aBlockWithTheOpenerClosesTheWholeThreadOfAPassageAndAMuteClosesNothing(Restriction restriction) throws Exception {
        long root = passageComment(opener, null);
        long reply = passageComment(replier, root);
        impose(restriction);

        for (long message : new long[]{root, reply}) {
            gestures("/api/passages/comments/" + message, restriction);
            call(reader, "GET", "/api/passages/annotations/" + message + "/anchor", null,
                    restriction == Restriction.NONE ? 200 : 404);
            call(reader, "POST", passageComments(), passageBody(message), allowed(restriction) ? 201 : 404);
            outlastTheFloodLimit();
        }

        reportsCloseTheThread("PASSAGE_COMMENT", "/api/passages/comments/", root, reply, restriction);
        call(reader, "GET", "/api/passages/annotations/" + reply + "/anchor", null, 404);
        call(reader, "POST", passageComments(), passageBody(root), 404);
    }

    @Test
    void aWithdrawnCommentTakesNoGestureWhileTheRepliesUnderItStillDo() throws Exception {
        long root = passageComment(opener, null);
        long reply = passageComment(replier, root);
        call(opener, "DELETE", "/api/passages/annotations/" + root, null, 204);

        call(reader, "GET", "/api/passages/comments/" + root + "/reactions", null, 404);
        call(reader, "PUT", "/api/passages/comments/" + root + "/vote", Map.of("value", 1), 404);
        call(reader, "POST", passageComments(), passageBody(root), 404);
        report("PASSAGE_COMMENT", root, 404);
        gestures("/api/passages/comments/" + reply, Restriction.NONE);
        report("PASSAGE_COMMENT", reply, 204);
    }

    @Test
    void theReportOfAReplyShowsTheModeratorWhatItAnswersEvenWhenTheReporterMutesItsAuthor() throws Exception {
        impose(Restriction.READER_MUTES);
        long chapterReply = chapterComment(replier, chapterComment(opener, null));
        long passageReply = passageComment(replier, passageComment(opener, null));

        report("CHAPTER_COMMENT", chapterReply, 204);
        report("PASSAGE_COMMENT", passageReply, 204);

        assertThat(jdbc.sql("SELECT evidence->>'parent_body' FROM social_report WHERE reporter_id = ?").param(reader.id())
                .query(String.class).list()).containsExactly("Text", "Text");
    }

    /** A report may be sent again after a lost answer. Until then the thread takes gestures, and none afterwards. */
    private void reportsCloseTheThread(String kind, String path, long root, long reply, Restriction restriction)
            throws Exception {
        int accepted = allowed(restriction) ? 204 : 404;

        report(kind, root, accepted);
        report(kind, root, accepted);
        report(kind, reply, accepted);
        call(reader, "PUT", path + reply + "/reactions", Map.of("emoji", "🔥"), 404);
        call(reader, "PUT", path + root + "/vote", Map.of("value", 1), 404);
    }

    private void gestures(String path, Restriction restriction) throws Exception {
        int expected = allowed(restriction) ? 200 : 404;
        call(reader, "PUT", path + "/reactions", Map.of("emoji", "🔥"), expected);
        call(reader, "PUT", path + "/vote", Map.of("value", 1), expected);
        call(reader, "GET", path + "/reactions", null, expected);
    }

    private void report(String kind, long message, int expected) throws Exception {
        call(reader, "POST", "/api/community/" + kind + "/" + message + "/reports", Map.of("reasonCode", "SPAM"), expected);
    }

    private static boolean allowed(Restriction restriction) {
        return restriction == Restriction.NONE || restriction == Restriction.READER_MUTES;
    }

    private void impose(Restriction restriction) throws Exception {
        switch (restriction) {
            case READER_BLOCKS -> call(reader, "PUT", "/api/me/blocks/" + opener.id(), null, 204);
            case OPENER_BLOCKS -> call(opener, "PUT", "/api/me/blocks/" + reader.id(), null, 204);
            case READER_MUTES -> call(reader, "PUT", "/api/me/mutes/" + opener.id(), null, 204);
            case NONE -> { }
        }
    }

    private long chapterComment(Member author, @Nullable Long parent) throws Exception {
        Map<String, Object> body = parent == null ? Map.of("body", "Text") : Map.of("body", "Text", "parentId", parent);

        return call(author, "POST", chapterComments(), body, 201);
    }

    private long passageComment(Member author, @Nullable Long parent) throws Exception {
        return call(author, "POST", passageComments(), passageBody(parent), 201);
    }

    private static Map<String, Object> passageBody(@Nullable Long parent) {
        var body = new HashMap<String, Object>(Map.of("blockIndex", 0, "textHash", HASH, "body", "Text"));

        if (parent != null) {
            body.put("parentId", parent);
        }

        return body;
    }

    private String chapterComments() {
        return "/api/chapters/" + chapter + "/comments";
    }

    private String passageComments() {
        return "/api/chapters/" + chapter + "/passages/comments";
    }

    /** A member waits between two messages: the limit counts from the time of the last one. */
    private void outlastTheFloodLimit() {
        jdbc.sql("UPDATE chapter_comment SET created_at = created_at - interval '1 minute' WHERE chapter_id = ?")
                .param(chapter).update();
        jdbc.sql("UPDATE passage_annotation SET created_at = created_at - interval '1 minute' WHERE chapter_id = ?")
                .param(chapter).update();
    }

    /** @return the id of what was written, 0 when the answer holds none */
    private long call(Member member, String method, String path, @Nullable Object body, int expected) throws Exception {
        var builder = request(HttpMethod.valueOf(method), path).with(user(member.email()));

        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
        }

        byte[] response = mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsByteArray();

        return response.length == 0 ? 0 : JSON.readTree(response).path("id").asLong(0);
    }

    private Member member(String name) {
        String email = name + UUID.randomUUID() + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(name + UUID.randomUUID().toString().substring(0, 8), email).query(Long.class).single();
        users.add(id);
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(id).update();

        return new Member(id, email);
    }

    private record Member(long id, String email) {}
}
