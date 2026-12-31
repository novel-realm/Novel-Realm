package com.novelrealm.module.social.membercomments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class MemberCommentsControllerIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private Member author;
    private Member viewer;
    private Member opener;
    private long novel;
    private long first;
    private long second;

    @BeforeEach
    void prepare() {
        // The column comes with the customisation of the profile; the test schema may predate it.
        jdbc.sql("ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS show_comments boolean NOT NULL DEFAULT false").update();
        author = member("Author");
        viewer = member("Viewer");
        opener = member("Opener");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        first = chapter(1);
        second = chapter(2);
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    @Test
    void commentsAreHiddenFromOthersUntilTheMemberShowsThem() throws Exception {
        chapterComment(first, "Hello @" + viewer.pseudo(), "2026-12-01 10:00:00");

        assertThat(call(author, author.comments(), 200).at("/items/0/body").asString()).startsWith("Hello");
        call(viewer, author.comments(), 404);
        call(viewer, author.comments() + "?preview=true", 404);
        showComments(true);

        assertThat(call(viewer, author.comments(), 200).get("items").size()).isEqualTo(1);
        jdbc.sql("UPDATE social_preference SET private_profile = true WHERE user_id = ?").param(author.id()).update();
        call(viewer, author.comments(), 404);
    }

    @Test
    void eachCommentLocatesTheEditionOfItsChapterAndTheChapter() throws Exception {
        jdbc.sql("UPDATE chapters SET address = '/chapter/' || chapter_number WHERE id IN (?, ?)").params(first, second)
                .update();
        chapterComment(first, "First", "2026-12-01 10:00:00");
        chapterComment(second, "Second", "2026-12-02 10:00:00");

        JsonNode items = call(author, author.comments(), 200).get("items");

        assertThat(items.at("/0/chapterRef/chapterId").asLong()).isEqualTo(second);
        assertThat(items.at("/0/chapterRef/address").asString()).isEqualTo("/chapter/2");
        assertThat(items.at("/1/chapterRef/address").asString()).isEqualTo("/chapter/1");
        assertThat(items.at("/1/novelRef/novelId").asLong()).isEqualTo(novel);
        assertThat(items.at("/1/novelRef/address").asString()).isEqualTo("novel-" + novel);
    }

    @Test
    void aCommentPastTheProgressOfTheViewerIsGatedUntilRevealed() throws Exception {
        long comment = chapterComment(second, "The twist", "2026-12-01 10:00:00");
        passageComment(first, "A line", "2026-12-02 10:00:00");
        showComments(true);
        read(viewer, first);

        JsonNode page = call(viewer, author.comments(), 200);

        assertThat(page.at("/items/0/kind").asString()).isEqualTo("PASSAGE");
        assertThat(page.at("/items/0/passageExcerpt").asString()).isEqualTo("Opening line");
        assertThat(page.at("/items/0/blockIndex").asInt()).isZero();
        assertThat(page.at("/items/1/spoilerHidden").asBoolean()).isTrue();
        assertThat(page.at("/items/1/body").isNull()).isTrue();
        assertThat(page.at("/items/1/chapterNumber").asInt()).isEqualTo(2);
        JsonNode revealed = call(viewer, "POST", author.comments() + "/CHAPTER/" + comment + "/reveal", 200);
        assertThat(revealed.get("body").asString()).isEqualTo("The twist");
        assertThat(call(author, author.comments(), 200).at("/items/1/spoilerHidden").asBoolean()).isFalse();
    }

    @Test
    void aPassageCommentQuotesTheExcerptItKeptWithItsStoredAnchor() throws Exception {
        long comment = passageComment(first, "A line", "2026-12-02 10:00:00");
        String closing = BlockHashes.of("Closing line");
        jdbc.sql("UPDATE passage_annotation SET block_index = 5, next_hash = ?, excerpt = 'Kept start' WHERE id = ?")
                .params(closing, comment).update();
        showComments(true);
        read(viewer, first);

        JsonNode item = call(viewer, author.comments(), 200).at("/items/0");

        assertThat(item.at("/passageExcerpt").asString()).isEqualTo("Kept start");
        assertThat(item.at("/blockIndex").asInt()).isEqualTo(5);
        assertThat(item.at("/prevHash").isNull()).isTrue();
        assertThat(item.at("/nextHash").asString()).isEqualTo(closing);
    }

    @Test
    void aChapterTheViewerSkippedOpensOnceALaterOneIsRead() throws Exception {
        chapterComment(first, "Skipped", "2026-12-01 10:00:00");
        showComments(true);
        read(viewer, second);

        JsonNode comment = call(viewer, author.comments(), 200).at("/items/0");

        assertThat(comment.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(comment.get("body").asString()).isEqualTo("Skipped");
    }

    @Test
    void aNovelNotStartedShowsMarksWithTheComment() throws Exception {
        chapterComment(second, "Open", "2026-12-01 10:00:00");
        long marked = chapterComment(first, "Marked", "2026-12-02 10:00:00");
        jdbc.sql("UPDATE chapter_comment SET is_spoiler = true WHERE id = ?").param(marked).update();
        showComments(true);

        JsonNode page = call(viewer, author.comments(), 200);

        assertThat(page.at("/items/0/spoilerHidden").asBoolean()).isFalse();
        assertThat(page.at("/items/0/body").asString()).isEqualTo("Marked");
        assertThat(page.at("/items/0/spoiler").asBoolean()).isTrue();
        assertThat(page.at("/items/1/body").asString()).isEqualTo("Open");
        assertThat(call(author, author.comments(), 200).at("/items/0/body").asString()).isEqualTo("Marked");
        read(viewer, first);
        JsonNode reached = call(viewer, author.comments(), 200).at("/items/0");
        assertThat(reached.get("body").asString()).isEqualTo("Marked");
        assertThat(reached.get("spoiler").asBoolean()).isTrue();
    }

    @Test
    void theSettingOfTheViewerDecidesForTheNovelsTheyReadAndTheOnesTheyDidNot() throws Exception {
        chapterComment(second, "Beyond", "2026-12-01 10:00:00");
        showComments(true);

        spoilers(viewer, "ALWAYS");
        assertThat(call(viewer, author.comments(), 200).at("/items/0/spoilerHidden").asBoolean()).isTrue();
        read(viewer, first);
        spoilers(viewer, "NEVER");
        assertThat(call(viewer, author.comments(), 200).at("/items/0/spoilerHidden").asBoolean()).isFalse();
        spoilers(viewer, "READING");
        assertThat(call(viewer, author.comments(), 200).at("/items/0/spoilerHidden").asBoolean()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"BLOCKS", "BLOCKED", "MUTES"})
    void aReplyInTheThreadOfABlockedMemberLeavesTheListOfAVisitorAndStaysInTheOwnersOwn(String relation) throws Exception {
        long root = comment("chapter_comment", opener, "Root", null);
        comment("chapter_comment", author, "Under a chapter", root);
        long passage = comment("passage_annotation", opener, "Root", null);
        comment("passage_annotation", author, "On a passage", passage);
        chapterComment(first, "Alone", "2026-12-01 10:00:00");
        showComments(true);
        assertThat(call(viewer, author.comments(), 200).get("items").size()).isEqualTo(3);

        restrict(relation.equals("BLOCKED") ? opener : viewer, relation.equals("BLOCKED") ? viewer : opener,
                relation.equals("MUTES") ? "MUTE" : "BLOCK");
        restrict(author, opener, "BLOCK");

        assertThat(bodies(call(viewer, author.comments(), 200))).containsExactlyElementsOf(relation.equals("MUTES")
                ? List.of("On a passage", "Under a chapter", "Alone") : List.of("Alone"));
        assertThat(bodies(call(author, author.comments(), 200))).contains("On a passage", "Under a chapter", "Alone");
    }

    @Test
    void whatAVisitorReportedLeavesTheProfileForThemAloneWithTheRepliesOfItsThread() throws Exception {
        long root = comment("chapter_comment", opener, "Root", null);
        comment("chapter_comment", author, "In the thread", root);
        long passage = comment("passage_annotation", author, "On a passage", null);
        long kept = chapterComment(first, "Answered", "2026-12-01 10:00:00");
        long answer = comment("chapter_comment", opener, "Answer", kept);
        showComments(true);
        assertThat(call(viewer, author.comments(), 200).at("/items/2/replyCount").asLong()).isEqualTo(1);

        reported("CHAPTER_COMMENT", root, opener);
        reported("CHAPTER_COMMENT", answer, opener);
        reported("PASSAGE_COMMENT", passage, author);

        JsonNode page = call(viewer, author.comments(), 200);
        assertThat(bodies(page)).containsExactly("Answered");
        assertThat(page.at("/items/0/replyCount").asLong()).isZero();
        call(viewer, "POST", author.comments() + "/PASSAGE/" + passage + "/reveal", 404);
        assertThat(bodies(call(author, author.comments(), 200))).hasSize(3);
        assertThat(bodies(call(opener, author.comments(), 200))).hasSize(3);
    }

    @Test
    void aProfileGivesAnUnmarkedAnswerTheProtectionOfItsThread() throws Exception {
        long root = comment("passage_annotation", opener, "The captain falls", null);
        comment("passage_annotation", author, "He dies there", root);
        showComments(true);
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = true WHERE id = ?").param(root).update();

        JsonNode gated = call(viewer, author.comments(), 200).at("/items/0");

        assertThat(gated.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(gated.get("spoiler").asBoolean()).isTrue();
        assertThat(gated.get("body").asString()).isEqualTo("He dies there");
        read(viewer, first);
        assertThat(call(viewer, author.comments(), 200).at("/items/0/body").asString()).isEqualTo("He dies there");
    }

    @Test
    void theTitleOfAChapterWaitsBehindTheVeilWithTheComment() throws Exception {
        jdbc.sql("UPDATE chapters SET address = '/interlude', source_number = NULL WHERE id = ?").param(second)
                .update();
        long comment = chapterComment(second, "The twist", "2026-12-01 10:00:00");
        showComments(true);
        read(viewer, first);

        JsonNode gated = call(viewer, author.comments(), 200).at("/items/0");

        assertThat(gated.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(gated.get("chapterTitle").asString()).isEmpty();
        assertThat(gated.get("chapterNumber").asInt()).isEqualTo(2);
        assertThat(gated.at("/chapterRef/chapterId").asLong()).isEqualTo(second);
        assertThat(gated.at("/chapterRef/address").asString()).isEqualTo("/interlude");
        assertThat(gated.at("/chapterRef/number").isNull()).isTrue();
        assertThat(gated.at("/chapterRef/title").asString()).isEmpty();
        assertThat(call(viewer, "POST", author.comments() + "/CHAPTER/" + comment + "/reveal", 200).get("chapterTitle")
                .asString()).isEqualTo("Title");
    }

    @Test
    void aMentionOfAMemberTheVisitorCannotSeeIsPlainTextAsInTheChapter() throws Exception {
        long comment = chapterComment(first, "Hello @" + opener.pseudo(), "2026-12-01 10:00:00");
        jdbc.sql("""
                INSERT INTO comment_mention(source_kind, source_id, mentioned_user_id, handle, created_at)
                VALUES ('CHAPTER_COMMENT', ?, ?, ?, now())
                """).params(comment, opener.id(), opener.pseudo()).update();
        showComments(true);
        assertThat(call(viewer, author.comments(), 200).at("/items/0/mentions/0/userId").asLong()).isEqualTo(opener.id());

        restrict(opener, viewer, "BLOCK");

        assertThat(call(viewer, author.comments(), 200).at("/items/0/mentions").size()).isZero();
        assertThat(call(author, author.comments(), 200).at("/items/0/mentions").size()).isOne();
        jdbc.sql("DELETE FROM social_restriction WHERE owner_id = ?").param(opener.id()).update();
        restrict(viewer, opener, "MUTE");
        assertThat(call(viewer, author.comments(), 200).at("/items/0/mentions").size()).isZero();
    }

    @Test
    void pagesFollowEachOtherWithoutRepeatingAComment() throws Exception {
        chapterComment(first, "One", "2026-12-01 10:00:00");
        passageComment(first, "Two", "2026-12-01 10:00:00");
        chapterComment(first, "Three", "2026-12-03 10:00:00");

        JsonNode page = call(author, author.comments() + "?limit=2", 200);
        JsonNode next = call(author, author.comments() + "?limit=2&cursor=" + page.get("nextCursor").asString(), 200);

        assertThat(page.at("/items/0/body").asString()).isEqualTo("Three");
        assertThat(page.at("/items/1/body").asString()).isEqualTo("Two");
        assertThat(next.at("/items/0/body").asString()).isEqualTo("One");
        assertThat(next.get("nextCursor").isNull()).isTrue();
    }

    private void showComments(boolean shown) {
        jdbc.sql("""
                INSERT INTO social_preference(user_id, show_comments) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET show_comments = excluded.show_comments
                """).params(author.id(), shown).update();
    }

    private void spoilers(Member member, String mode) {
        jdbc.sql("""
                INSERT INTO social_preference(user_id, spoiler_mode) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET spoiler_mode = excluded.spoiler_mode
                """).params(member.id(), mode).update();
    }

    private void read(Member member, long chapter) {
        new MemberRows(jdbc).read(member.id(), chapter);
    }

    private long chapterComment(long chapter, String body, String at) {
        return jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, created_at, updated_at)
                VALUES (?, ?, ?, cast(? AS timestamp), cast(? AS timestamp)) RETURNING id
                """).params(chapter, author.id(), body, at, at).query(Long.class).single();
    }

    private long passageComment(long chapter, String body, String at) {
        return jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind,
                    body, excerpt, is_private, created_at)
                VALUES (?, ?, 0, ?, 0, 0, 'COMMENT', ?, 'Opening line', false, cast(? AS timestamp)) RETURNING id
                """).params(chapter, author.id(), BlockHashes.of("Opening line"), body, at).query(Long.class).single();
    }

    /** A comment under the first chapter, or on a passage of it, in the thread of {@code root} when there is one. */
    private long comment(String table, Member writer, String body, @Nullable Long root) {
        long id = table.equals("chapter_comment") ? chapterComment(first, body, "2026-12-02 10:00:00")
                : passageComment(first, body, "2026-12-03 10:00:00");
        jdbc.sql("UPDATE " + table + " SET user_id = ?, parent_id = ? WHERE id = ?").param(writer.id()).param(root)
                .param(id).update();

        return id;
    }

    private void reported(String kind, long target, Member writer) {
        jdbc.sql("""
                INSERT INTO social_report(reporter_id, member_id, kind, target_id, reason_code) VALUES (?, ?, ?, ?, 'SPAM')
                """).params(viewer.id(), writer.id(), kind, target).update();
    }

    private void restrict(Member owner, Member member, String kind) {
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, ?)")
                .params(owner.id(), member.id(), kind).update();
    }

    private static List<String> bodies(JsonNode page) {
        return page.get("items").findValues("body").stream().map(JsonNode::asString).toList();
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);

        return new Member(id, email, pseudo);
    }

    private long chapter(int number) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, ?, 'Title', now(), '/c/' || ?
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).params(number, number, novel).query(Long.class).single();
    }

    private JsonNode call(Member member, String path, int expected) throws Exception {
        return call(member, "GET", path, expected);
    }

    private JsonNode call(Member member, String method, String path, int expected) throws Exception {
        String response = mvc.perform(request(HttpMethod.valueOf(method), path).with(user(member.email())))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private record Member(long id, String email, String pseudo) {

        String comments() {
            return "/api/members/" + id + "/comments";
        }
    }
}
