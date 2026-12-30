package com.novelrealm.module.messaging.share;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;

class MessageShareServiceCardsTest extends MessageShareServiceFixtureTest {

    @MockitoSpyBean private JdbcClient queries;

    @Test
    void aMarkedNovelCarriesItsOwnWordsAndAuthorWithoutChangingTheBookOnEdit() throws Exception {
        var sent = send("NOVEL", novel, true);
        long id = sent.get("id").asLong();
        var received = message(bob, id, "");
        var line = api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage");

        assertThat(received.at("/share/novelTitle").asString()).isEqualTo("Book");
        assertThat(received.at("/share/novelAuthor").asString()).isEqualTo("Writer");
        assertThat(received.at("/share/coverUrl").asString()).isEqualTo("/book.jpg");
        assertThat(received.at("/share/spoiler").asBoolean()).isTrue();
        assertThat(received.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(received.get("text").asString()).isEqualTo("Finale @" + carol.name());
        assertThat(received.at("/mentions/0/id").asLong()).isEqualTo(carol.id());
        assertThat(line.get("text").isNull()).isTrue();
        assertThat(line.at("/share/spoilerHidden").asBoolean()).isTrue();

        var changed = api.call(alice, "PATCH", messages + "/" + id, Map.of("text", "Try it", "spoiler", false), 200);
        assertThat(changed.at("/share/novelId").asLong()).isEqualTo(novel);
        assertThat(changed.at("/share/spoiler").asBoolean()).isFalse();
        assertThat(changed.get("mentions").isEmpty()).isTrue();
        assertThat(api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/text").asString()).isEqualTo("Try it");
    }

    @Test
    void aMessageKeepsItsSnapshotButNamesTheWorkInTheReadersLibraryAfterAMerge() throws Exception {
        long chapter = chapter();
        long page = send("CHAPTER", chapter, false).get("id").asLong();
        long book = send("NOVEL", novel, false).get("id").asLong();
        long absorbed = novel;
        novel = jdbc.sql("""
                INSERT INTO novels(title, author, created_at, updated_at)
                VALUES ('Collected', 'Known author', now(), now()) RETURNING id
                """).query(Long.class).single();
        jdbc.sql("UPDATE chapters SET novel_id = ?, source_number = 3.5 WHERE id = ?").params(novel, chapter).update();
        jdbc.sql("UPDATE novel_editions SET novel_id = ?, merged_at = now() WHERE novel_id = ?").params(novel, absorbed).update();
        jdbc.sql("DELETE FROM novels WHERE id = ?").param(absorbed).update();
        jdbc.sql("INSERT INTO work_merge(kept_novel_id, absorbed_novel_id, absorbed_title) VALUES (?, ?, 'Book')")
                .params(novel, absorbed).update();

        try {
            var last = api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/share");
            var shared = message(bob, book, "").get("share");
            var part = message(bob, page, "?reveal=true").get("share");

            assertThat(shared.get("novelId").asLong()).isEqualTo(novel);
            assertThat(shared.at("/novelRef/novelId").asLong()).isEqualTo(novel);
            assertThat(shared.get("novelTitle").asString()).isEqualTo("Book");
            assertThat(shared.get("coverUrl").asString()).isEqualTo("/book.jpg");
            assertThat(shared.get("novelAuthor").asString()).isEqualTo("Known author");
            assertThat(last).isEqualTo(shared);
            assertThat(part.get("novelId").asLong()).isEqualTo(novel);
            assertThat(part.get("novelAuthor").asString()).isEqualTo("Known author");
            assertThat(part.get("chapterNumber").asInt()).isOne();
            assertThat(part.at("/chapterRef/number").asDouble()).isEqualTo(3.5);
        } finally {
            jdbc.sql("DELETE FROM work_merge WHERE absorbed_novel_id = ?").param(absorbed).update();
        }
    }

    @Test
    void aChapterKeepsItsCoverAndNumberWhileItsTitleNoteAndMentionsWaitForOneReveal() throws Exception {
        long chapter = chapter();
        jdbc.sql("UPDATE chapters SET source_number = 1 WHERE id = ?").param(chapter).update();
        long id = send("CHAPTER", chapter, true).get("id").asLong();
        alwaysHide();

        var hidden = message(bob, id, "");
        var shown = message(bob, id, "?reveal=true");

        assertThat(hidden.get("spoiler").asBoolean()).isTrue();
        assertThat(hidden.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(hidden.at("/share/chapterNumber").asInt()).isOne();
        assertThat(hidden.at("/share/coverUrl").asString()).isEqualTo("/book.jpg");
        assertThat(hidden.at("/share/novelAuthor").asString()).isEqualTo("Writer");
        assertThat(hidden.at("/share/chapterUnnumbered").asBoolean()).isFalse();
        assertThat(hidden.at("/share/chapterTitle").isMissingNode()).isTrue();
        assertThat(hidden.at("/share/chapterRef").isNull()).isTrue();
        assertThat(hidden.at("/share/chapterSourceNumber")).isEqualTo(shown.at("/share/chapterRef/number"));
        assertThat(hidden.get("text").isNull()).isTrue();
        assertThat(hidden.get("mentions").isEmpty()).isTrue();
        assertThat(shown.at("/share/chapterTitle").asString()).isEqualTo("Chapter");
        assertThat(shown.get("text").asString()).isEqualTo("Finale @" + carol.name());
        assertThat(shown.at("/mentions/0/id").asLong()).isEqualTo(carol.id());
        assertThat(shown.get("spoilerHidden").asBoolean()).isFalse();
    }

    @Test
    void aSharedQuoteRetainsItsDesignAndAnchorAfterDeletion() throws Exception {
        long quote = quote();
        var design = Map.of("schema", 2, "look", Map.of("template", "VOILE", "tint", "PAPER"), "ratio", "PORTRAIT",
                "picture", Map.of("source", "COVER", "zoom", 1), "rewrite", "Danger",
                "signature", Map.of("chapterTitle", true, "author", true, "reader", false));
        api.call(alice, "PUT", "/api/quotes/" + quote + "/card", design, 200);
        long post = postForQuote(quote);
        var card = api.get(bob, "/api/social/posts/" + post).at("/content/card");
        var sent = send("QUOTE", quote, false);
        long id = sent.get("id").asLong();
        alwaysHide();

        var hidden = message(bob, id, "");
        var shown = message(bob, id, "?reveal=true");

        assertThat(hidden.at("/share/chapterUnnumbered").asBoolean()).isTrue();
        assertThat(hidden.at("/share/card").isMissingNode()).isTrue();
        assertThat(hidden.toString()).doesNotContain("Secret", "Danger", "Finale", carol.name());
        assertThat(shown.at("/share/card")).isEqualTo(card);
        assertThat(shown.at("/share/card/design/rewrite").asString()).isEqualTo("Danger");
        assertThat(shown.at("/share/quoteText").asString()).isEqualTo("Secret");
        assertThat(shown.get("text")).isEqualTo(sent.get("text"));

        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);
        var snapshot = message(bob, id, "?reveal=true");
        assertThat(snapshot.at("/share/card")).isEqualTo(card);
        assertThat(message(bob, id, "/anchor?reveal=true").at("/textHash").asString()).isNotEmpty();
        assertThat(snapshot.at("/share/quoteText").asString()).isEqualTo("Secret");
    }

    @Test
    void aSharedPostKeepsItsGifAndMentionBehindTheGateAndFiltersLinksForTheReader() throws Exception {
        long post = postByCarol("Title");
        String still = "https://klipy.com/preview.jpg";
        jdbc.sql("UPDATE social_post SET gif_url = 'https://klipy.com/story.gif', gif_preview_url = ? WHERE id = ?")
                .params(still, post).update();
        var edit = Map.of("text", "For @" + alice.name(), "mentionedUserIds", List.of(alice.id()), "chapterId", chapter());
        api.call(carol, "PATCH", "/api/social/posts/" + post, edit, 200);
        long message = share(alice, post, 201).get("id").asLong();
        alwaysHide();

        var closed = message(bob, message, "");
        assertThat(closed.at("/post/spoilerHidden").asBoolean()).isTrue();
        assertThat(closed.toString()).doesNotContain("klipy", "For @", "\"handle\"");
        var open = message(bob, message, "?reveal=true").get("post");
        assertThat(open.get("thumbnailUrl").asString()).isEqualTo(still);
        assertThat(open.at("/post/content/gif/previewUrl").asString()).isEqualTo(still);
        assertThat(open.at("/post/content/mentions/0/userId").asLong()).isEqualTo(alice.id());

        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, 'MUTE')")
                .params(bob.id(), alice.id()).update();
        assertThat(message(bob, message, "?reveal=true").at("/post/post/content/mentions")).isEmpty();
    }

    @Test
    void forwardingNeverRevealsAnotherWritersPostToTheSender() throws Exception {
        long post = postByCarol("The last page");
        jdbc.sql("UPDATE social_post SET chapter_id = ? WHERE id = ?").params(chapter(), post).update();
        alwaysHide();
        var sent = send("POST", post, false);
        long id = sent.get("id").asLong();
        var forward = Map.of("clientId", UUID.randomUUID(), "kind", "POST", "objectId", post, "text", "My note");
        var sentBack = api.call(bob, "POST", messages, forward, 201);
        var preview = api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage");
        share(alice, post, 201);
        clearInvocations(queries);

        var page = api.get(bob, messages);
        verify(queries).sql(contains("social_post_access"));
        var incoming = page.at("/items/0");
        var own = page.at("/items/1");
        var shown = message(bob, id, "?reveal=true");

        assertThat(page.at("/items/2/post")).isEqualTo(incoming.get("post"));
        assertThat(incoming.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(incoming.get("mentions").isEmpty()).isTrue();
        assertThat(incoming.toString()).doesNotContain("The last page", "Finale");
        assertThat(incoming.at("/post/post")).isEqualTo(api.get(bob, "/api/social/posts/" + post));
        assertThat(sentBack.get("post")).isEqualTo(incoming.get("post"));
        assertThat(own.get("post")).isEqualTo(incoming.get("post"));
        assertThat(own.get("text").asString()).isEqualTo("My note");
        assertThat(preview.get("text").asString()).isEqualTo("My note");
        assertThat(preview.at("/post/spoilerHidden").asBoolean()).isTrue();
        assertThat(preview.toString()).doesNotContain("The last page");
        assertThat(own.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(shown.at("/post/post/content/text").asString()).isEqualTo("The last page");
        assertThat(message(bob, sentBack.get("id").asLong(), "?reveal=true").at("/post/post"))
                .isEqualTo(shown.at("/post/post"));
        assertThat(shown.get("text")).isEqualTo(sent.get("text"));
        assertThat(api.get(bob, MessagingApiClient.CHATS + "?q=finale").get("items").isEmpty()).isTrue();
        assertThat(pushes.payload(new DirectPushEvent(bob.id(), sent.get("conversationId").asLong(), id)).orElseThrow())
                .containsEntry("previewKind", "HIDDEN");
        var answer = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "replyToId", id, "text", "Later");
        assertThat(api.call(bob, "POST", messages, answer, 201).at("/reply/spoilerHidden").asBoolean()).isTrue();
    }

    @Test
    void thePostAuthorSeesTheirOwnPostButTheSendersMarkStillProtectsTheMessage() throws Exception {
        long post = postByCarol("The reveal");
        jdbc.sql("UPDATE social_post SET author_id = ?, chapter_id = ?, is_spoiler = true WHERE id = ?")
                .params(bob.id(), chapter(), post).update();
        alwaysHide();
        var sent = send("POST", post, false);
        long id = sent.get("id").asLong();
        var received = message(bob, id, "");
        var event = new DirectPushEvent(bob.id(), sent.get("conversationId").asLong(), id);

        assertThat(received.at("/post/post/mine").asBoolean()).isTrue();
        assertThat(received.at("/post/post/spoiler").asBoolean()).isTrue();
        assertThat(received.at("/post/spoiler").asBoolean()).isFalse();
        assertThat(received.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(pushes.payload(event).orElseThrow()).containsEntry("previewKind", "TEXT");

        api.call(alice, "PATCH", messages + "/" + id, Map.of("text", "Finale", "spoiler", true), 200);
        var marked = message(bob, id, "");
        var preview = api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage");

        assertThat(marked.at("/post/spoiler").asBoolean()).isTrue();
        assertThat(marked.at("/post/post")).isEqualTo(received.at("/post/post"));
        assertThat(preview.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(preview.toString()).doesNotContain("The reveal", "Finale");
        assertThat(pushes.payload(event).orElseThrow()).containsEntry("spoilerHidden", "true");
    }

    @Test
    void sendingAndEditingTheBodyOfACardKeepsTheNoteAndItsRetryKey() throws Exception {
        var client = UUID.randomUUID();
        var share = Map.of("clientId", client, "kind", "NOVEL", "objectId", novel, "body", "First");
        var sent = api.call(alice, "POST", messages, share, 201);

        assertThat(sent.get("text").asString()).isEqualTo("First");
        var retry = Map.of("clientId", client, "kind", "NOVEL", "objectId", novel, "text", "First", "spoiler", false);
        assertThat(api.call(alice, "POST", messages, retry, 201).get("id")).isEqualTo(sent.get("id"));

        var updated = api.call(alice, "PATCH", messages + "/" + sent.get("id").asLong(), Map.of("body", "Second"), 200);
        assertThat(updated.get("text").asString()).isEqualTo("Second");
    }

    @Test
    void losingAccessToAnUnreadPostDoesNotUnveilTheNoteOrMentions() throws Exception {
        long post = postByCarol("Plot");
        jdbc.sql("UPDATE social_post SET chapter_id = ? WHERE id = ?").params(chapter(), post).update();
        long id = send("POST", post, false).get("id").asLong();
        alwaysHide();

        assertThat(message(bob, id, "").get("spoilerHidden").asBoolean()).isTrue();
        api.call(bob, "PUT", "/api/social/posts/" + post + "/hidden", null, 204);
        assertThat(message(bob, id, "").toString()).doesNotContain("Finale", carol.name(), "Plot");

        jdbc.sql("DELETE FROM social_post WHERE id = ?").param(post).update();
        var unavailable = message(bob, id, "");
        assertThat(unavailable.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(unavailable.get("mentions").isEmpty()).isTrue();
        assertThat(unavailable.get("text").isNull()).isTrue();

        var revealed = message(bob, id, "?reveal=true");
        assertThat(revealed.at("/post/available").asBoolean()).isFalse();
        assertThat(revealed.get("text").asString()).startsWith("Finale");
        assertThat(revealed.toString()).doesNotContain("Plot");
        assertThat(message(alice, id, "").get("text")).isEqualTo(revealed.get("text"));
    }

    private JsonNode send(String kind, long object, boolean marked) throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", kind, "objectId", object, "text", "Finale @" + carol.name(),
                "mentionedUserIds", List.of(carol.id()), "spoiler", marked);

        return api.call(alice, "POST", messages, body, 201);
    }

    private void alwaysHide() throws Exception {
        api.call(bob, "PATCH", "/api/me/social-preferences", Map.of("spoilers", "ALWAYS"), 200);
    }
}
