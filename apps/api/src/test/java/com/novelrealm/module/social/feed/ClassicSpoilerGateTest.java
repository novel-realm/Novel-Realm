package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Android 1.13 draws a mark it does not know as if it were not there: the server keeps the words from it. */
class ClassicSpoilerGateTest extends SocialFeedControllerFixtureTest {

    private static final String CHATS = "/api/messaging/conversations";
    private static final String LINE = "Spoiler hidden";
    private static final String GIF = "https://static.klipy.com/ii/secret.gif";

    @Test
    void aMarkedCommentKeepsItsWordsGifMentionsAndRepliesCovered() throws Exception {
        String comments = "/api/chapters/" + chapter + "/comments";
        long root = comment(comments, Map.of("body", "Secret @" + viewer.pseudo(), "gifUrl", GIF, "spoiler", true,
                "mentionedUserIds", List.of(viewer.id())));
        comment(comments, Map.of("body", "Secret answer", "parentId", root, "spoiler", true));
        comment(comments, Map.of("body", "Open answer", "parentId", root));

        JsonNode old = old(viewer, comments).at("/content/0");

        assertThat(old.toString()).doesNotContain("Secret", "secret.gif");
        assertThat(old.get("body").asString()).isEqualTo(LINE);
        assertThat(old.get("mentions")).isEmpty();
        assertThat(old.at("/replies/0/body").asString()).isEqualTo(LINE);
        assertThat(old.at("/replies/1/body").asString()).isEqualTo(LINE);
        assertThat(get(viewer, comments).at("/content/0/replies/1/body").asString()).isEqualTo("Open answer");
        assertThat(old(author, comments).toString()).contains("Secret answer", "secret.gif");
        assertThat(get(viewer, comments).at("/content/0/body").asString()).startsWith("Secret");
        assertThat(get(viewer, comments).at("/content/0/spoiler").asBoolean()).isTrue();
    }

    @Test
    void aMarkedReviewKeepsItsWordsAndShowsItsStars() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        call(author, "PUT", reviews, Map.of("rating", 4, "body", "Secret ending", "spoiler", true), 200);

        JsonNode old = old(viewer, reviews).at("/content/0");

        assertThat(old.get("body").asString()).isEqualTo(LINE);
        assertThat(old.get("rating").asInt()).isEqualTo(4);
        assertThat(old(author, reviews).at("/content/0/body").asString()).isEqualTo("Secret ending");
        assertThat(get(viewer, reviews).at("/content/0/body").asString()).isEqualTo("Secret ending");
    }

    @Test
    void aMarkedMessageKeepsItsWordsItsGifAndTheNoteBesideACard() throws Exception {
        long post = publish(author, "post", Map.of("text", "Hello", "novelId", novel, "spoiler", true), 201).get("id").asLong();
        String chat = send(Map.of("kind", "TEXT", "text", "Secret words", "spoiler", true));
        send(Map.of("kind", "GIF", "gifUrl", GIF, "spoiler", true));
        send(Map.of("kind", "NOVEL", "objectId", novel, "text", "Secret note", "spoiler", true));
        send(Map.of("kind", "POST", "objectId", post, "text", "Secret opinion"));
        send(Map.of("kind", "NOVEL", "objectId", novel, "spoiler", true));
        send(Map.of("kind", "TEXT", "text", "Open words"));

        JsonNode old = old(viewer, chat + "/messages").get("items");

        assertThat(old.toString()).doesNotContain("Secret", "secret.gif");

        for (int covered = 0; covered < 4; covered++) {
            assertThat(old.at("/" + covered + "/text").asString()).isEqualTo(LINE);
        }

        assertThat(old.at("/4/text").isNull()).isTrue();
        assertThat(old.at("/5/text").asString()).isEqualTo("Open words");
        assertThat(old(author, chat + "/messages").toString()).contains("Secret words", "secret.gif", "Secret note");
        assertThat(get(viewer, chat + "/messages").toString()).contains("Secret words", "secret.gif", "Secret note");
    }

    @Test
    void theHeaderOfAMarkedPostOrCommentKeepsTheTitleOfItsChapter() throws Exception {
        jdbc.sql("UPDATE chapters SET title = 'Secret title' WHERE id = ?").param(chapter).update();
        jdbc.sql("UPDATE social_preference SET show_comments = true WHERE user_id = ?").param(author.id()).update();
        comment("/api/chapters/" + chapter + "/comments", Map.of("body", "Hello", "spoiler", true));
        var draft = Map.of("text", "Hello", "chapterId", chapter, "spoiler", true);
        long post = publish(author, "post", draft, 201).get("id").asLong();
        String comments = "/api/members/" + author.id() + "/comments";
        String opened = POSTS + "/" + post;

        for (String path : List.of(COMMUNITY, opened, comments)) {
            assertThat(old(viewer, path).toString()).as(path).doesNotContain("Secret title").contains("Hello");
            assertThat(old(author, path).toString()).as(path).contains("Secret title");
            assertThat(get(viewer, path).toString()).as(path).contains("Secret title");
        }

        assertThat(old(viewer, HttpMethod.POST, opened + "/reveal").toString()).contains("Secret title");
        assertThat(old(viewer, opened).at("/book/chapterRef/address").asString()).isEqualTo("/c/1");
    }

    private long comment(String path, Map<String, Object> body) throws Exception {
        return call(author, "POST", path, body, 201).get("id").asLong();
    }

    private String send(Map<String, Object> message) throws Exception {
        call(viewer, "PUT", author.follow(), null, 200);
        String chat = CHATS + "/" + call(author, "POST", CHATS, Map.of("memberId", viewer.id()), 200).get("id").asLong();
        var body = new HashMap<>(message);
        body.put("clientId", UUID.randomUUID());
        call(author, "POST", chat + "/messages", body, 201);

        return chat;
    }

    private JsonNode old(Member member, String path) throws Exception {
        return old(member, HttpMethod.GET, path);
    }

    private JsonNode old(Member member, HttpMethod method, String path) throws Exception {
        var sent = request(method, path).with(user(member.email())).locale(Locale.ENGLISH)
                .header(HttpHeaders.USER_AGENT, "okhttp/5.0.0");
        String answer = mvc.perform(sent).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(answer);
    }
}
