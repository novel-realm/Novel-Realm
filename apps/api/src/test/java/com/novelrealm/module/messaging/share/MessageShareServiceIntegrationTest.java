package com.novelrealm.module.messaging.share;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;

class MessageShareServiceIntegrationTest extends MessageShareServiceFixtureTest {

    @Test
    void aCardSharedFromAPostLeavesItsCaptionBehindAndKeepsThePostsAccessRules() throws Exception {
        long quote = quote();
        long post = postForQuote(quote);
        jdbc.sql("UPDATE social_post SET body = 'Post caption' WHERE id = ?").param(post).update();
        var key = UUID.randomUUID();
        var card = Map.of("clientId", key, "kind", "QUOTE", "quotePostId", post, "text", "My note");
        var sent = api.call(bob, "POST", messages, card, 201);
        long id = sent.get("id").asLong();

        var received = message(alice, id, "");
        assertThat(received.get("kind").asString()).isEqualTo("QUOTE");
        assertThat(received.get("text").asString()).isEqualTo("My note");
        assertThat(received.at("/share/quoteText").asString()).isEqualTo("Secret");
        assertThat(received.get("post").isNull()).isTrue();
        assertThat(sent.toString()).doesNotContain("Post caption");
        assertThat(api.call(bob, "POST", messages, card, 201).get("id")).isEqualTo(sent.get("id"));
        api.call(bob, "POST", messages, Map.of("clientId", key, "kind", "POST", "objectId", post, "text", "My note"), 409);

        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);
        assertThat(message(bob, id, "").at("/share/quoteText").asString()).isEqualTo("Secret");
        assertThat(message(bob, id, "/anchor?reveal=true").at("/textHash").asString()).isNotEmpty();

        jdbc.sql("UPDATE social_post SET hidden_at = now() WHERE id = ?").param(post).update();
        assertThat(message(bob, id, "?reveal=true").toString()).doesNotContain("Secret", "Post caption");
    }

    @Test
    void onlyAnAccessibleQuotePostCanSupplyACard() throws Exception {
        long post = postByCarol("Ordinary post");
        api.call(alice, "POST", messages, Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "quotePostId", post), 404);

        long published = postForQuote(quote());
        api.call(alice, "POST", messages, Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE",
                "quotePostId", published, "objectId", published), 400);
    }

    @Test
    void aSharedPostShowsItsAuthorExcerptImageAndBookToBothMembers() throws Exception {
        long post = postByCarol("Ce chapitre   m'a\nretourné.");
        jdbc.sql("""
                INSERT INTO social_media(owner_id, post_id, position, url, width, height, colour)
                VALUES (?, ?, 0, '/uploads/a.jpg', 800, 600, 0)
                """).params(carol.id(), post).update();

        var sent = share(alice, post, 201);
        var seen = message(bob, sent.get("id").asLong(), "");

        assertThat(sent.get("kind").asString()).isEqualTo("POST");
        assertThat(seen.at("/post/available").asBoolean()).isTrue();
        assertThat(seen.at("/post/post")).isEqualTo(api.get(bob, "/api/social/posts/" + post));
        assertThat(seen.at("/post/author/pseudo").asString()).isEqualTo(carol.name());
        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("Ce chapitre m'a retourné.");
        assertThat(seen.at("/post/thumbnailUrl").asString()).isEqualTo("/uploads/a.jpg");
        assertThat(seen.at("/post/bookTitle").asString()).isEqualTo("Book");
        assertThat(seen.get("share").isNull()).isTrue();
    }

    @Test
    void aPostOutOfTheReadersReachIsUnavailableWithoutItsContent() throws Exception {
        long post = postByCarol("Privé");
        api.follow(alice, carol);
        api.call(carol, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);
        long id = share(alice, post, 201).get("id").asLong();

        var hidden = message(bob, id, "");

        assertThat(hidden.at("/post/available").asBoolean()).isFalse();
        assertThat(message(bob, id, "?reveal=true").at("/post/post").isMissingNode()).isTrue();
        assertThat(hidden.at("/post/postId").asLong()).isEqualTo(post);
        assertThat(hidden.at("/post/author").isNull()).isTrue();
        assertThat(hidden.at("/post/excerpt").isNull()).isTrue();
        assertThat(message(alice, id, "").at("/post/excerpt").asString()).isEqualTo("Privé");
        assertThat(share(bob, post, 404).get("code").asString()).isEqualTo("RESOURCE_UNAVAILABLE");
    }

    @Test
    void aBlockedTakenDownOrDeletedPostIsUnavailable() throws Exception {
        long blocked = share(alice, postByCarol("Bloqué"), 201).get("id").asLong();
        long post = postByCarol("Retiré");
        long takenDown = share(alice, post, 201).get("id").asLong();
        long deleted = share(alice, postByCarol("Supprimé"), 201).get("id").asLong();

        api.call(bob, "PUT", "/api/me/blocks/" + carol.id(), null, 204);
        jdbc.sql("UPDATE social_post SET hidden_at = now() WHERE id = ?").param(post).update();
        jdbc.sql("DELETE FROM social_post WHERE author_id = ? AND body = 'Supprimé'").param(carol.id()).update();

        assertThat(message(bob, blocked, "").at("/post/available").asBoolean()).isFalse();
        assertThat(message(alice, blocked, "").at("/post/available").asBoolean()).isTrue();
        assertThat(message(alice, takenDown, "").at("/post/available").asBoolean()).isFalse();
        assertThat(message(alice, deleted, "").at("/post/available").asBoolean()).isFalse();
        assertThat(message(alice, deleted, "").at("/post/excerpt").isNull()).isTrue();
    }

    @Test
    void sendingARemovedPostReportsUnavailableContent() throws Exception {
        long erased = postByCarol("Effacé");
        long removed = postByCarol("Supprimé");
        long takenDown = postByCarol("Retiré");

        jdbc.sql("DELETE FROM social_post WHERE id = ?").param(erased).update();
        jdbc.sql("UPDATE social_post SET deleted_at = now(), body = NULL WHERE id = ?").param(removed).update();
        jdbc.sql("UPDATE social_post SET hidden_at = now() WHERE id = ?").param(takenDown).update();

        for (long gone : new long[] {erased, removed, takenDown}) {
            assertThat(share(alice, gone, 404).get("code").asString()).isEqualTo("RESOURCE_UNAVAILABLE");
        }
    }

    @Test
    void aSharedReviewBehindBothProtectionsKeepsItsStarsAndOpensInOneReveal() throws Exception {
        long chapter = chapter();
        long post = jdbc.sql("""
                WITH written AS (
                    INSERT INTO review(user_id, novel_id, rating, body, is_spoiler, created_at, updated_at)
                    VALUES (?, ?, 4, 'La fin', true, now(), now()) RETURNING *)
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, review_id)
                SELECT user_id, 'REVIEW', novel_id, ?, id FROM written RETURNING id
                """).params(carol.id(), novel, chapter).query(Long.class).single();
        long id = share(alice, post, 201).get("id").asLong();
        api.call(bob, "PATCH", "/api/me/social-preferences", Map.of("spoilers", "ALWAYS"), 200);

        var veiled = message(bob, id, "");
        var revealed = message(bob, id, "?reveal=true");

        assertThat(veiled.at("/post/spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.at("/post/excerpt").isNull()).isTrue();
        assertThat(veiled.at("/post/author/pseudo").asString()).isEqualTo(carol.name());
        assertThat(veiled.at("/post/chapterNumber").asInt()).isOne();
        assertThat(veiled.at("/post/rating").asInt()).isEqualTo(4);
        assertThat(veiled.at("/post/spoiler").asBoolean()).isTrue();
        assertThat(veiled.at("/post/bookTitle").asString()).isEqualTo("Book");
        assertThat(revealed.at("/post/excerpt").asString()).isEqualTo("La fin");
        assertThat(revealed.at("/post/rating").asInt()).isEqualTo(4);
        assertThat(revealed.at("/post/spoilerHidden").asBoolean()).isFalse();
        assertThat(message(alice, id, "").at("/post/spoilerHidden").asBoolean()).isFalse();
    }

    @Test
    void aMarkedPostSaysSoOnceOpenToItsReader() throws Exception {
        long marked = postByCarol("Elle survit");
        jdbc.sql("UPDATE social_post SET is_spoiler = true WHERE id = ?").param(marked).update();
        long plain = share(alice, postByCarol("Rien"), 201).get("id").asLong();
        long id = share(alice, marked, 201).get("id").asLong();

        var seen = message(bob, id, "");

        assertThat(seen.at("/post/spoilerHidden").asBoolean()).isFalse();
        assertThat(seen.at("/post/spoiler").asBoolean()).isTrue();
        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("Elle survit");
        assertThat(message(bob, plain, "").at("/post/spoiler").asBoolean()).isFalse();
        var line = api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/post");
        assertThat(line.get("excerpt").isNull()).isTrue();
        assertThat(line.toString()).doesNotContain("Elle survit");
        assertThat(line.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(line.get("author").get("pseudo").asString()).isEqualTo(carol.name());
        assertThat(api.get(alice, MessagingApiClient.CHATS).at("/items/0/lastMessage/post/excerpt").isNull()).isTrue();
        assertThat(api.get(bob, MessagingApiClient.CHATS + "/alerts").at("/items/0/messages/1/previewKind").asString())
                .isEqualTo("HIDDEN");

        var answer = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "Really?", "replyToId", id);
        var reply = api.call(bob, "POST", messages, answer, 201);
        assertThat(reply.at("/reply/excerpt").isNull()).isTrue();
        assertThat(reply.get("text").asString()).isEqualTo("Really?");
    }

    @Test
    void aSharedChapterLocatesItsEditionAndItselfAndAVeiledOneItsEditionAlone() throws Exception {
        long edition = jdbc.sql("SELECT id FROM novel_editions WHERE novel_id = ?").param(novel).query(Long.class).single();
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, address, created_at)
                VALUES (?, ?, 1, 'The duel', '/chapter/1', now()) RETURNING id
                """).params(novel, edition).query(Long.class).single();
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "CHAPTER", "objectId", chapter);
        long id = api.call(alice, "POST", messages, body, 201).get("id").asLong();
        api.call(bob, "PATCH", "/api/me/social-preferences", Map.of("spoilers", "ALWAYS"), 200);

        var sent = message(alice, id, "");
        var veiled = message(bob, id, "");

        assertThat(sent.at("/share/novelRef/editionId").asLong()).isEqualTo(edition);
        assertThat(sent.at("/share/novelRef/address").asString()).isEqualTo("novel-" + novel);
        assertThat(sent.at("/share/chapterRef/chapterId").asLong()).isEqualTo(chapter);
        assertThat(sent.at("/share/chapterRef/address").asString()).isEqualTo("/chapter/1");
        assertThat(veiled.at("/share/spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.at("/share/novelRef/editionId").asLong()).isEqualTo(edition);
        assertThat(veiled.at("/share/chapterRef").isNull()).isTrue();
    }

    @Test
    void markingTheMessageProtectsTheAnchorOfAnUnmarkedQuoteForTheRecipient() throws Exception {
        long id = sendQuote(quote());
        assertThat(message(bob, id, "/anchor").at("/chapterRef/title").asString()).isEqualTo("Chapter");

        api.call(alice, "PATCH", messages + "/" + id, Map.of("text", "The ending", "spoiler", true), 200);

        assertThat(message(bob, id, "/anchor").at("/chapterRef/title").asString()).isEmpty();
        assertThat(message(bob, id, "/anchor?reveal=true").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        assertThat(message(alice, id, "/anchor").at("/chapterRef/title").asString()).isEqualTo("Chapter");
    }

    @Test
    void deletingTheQuoteKeepsItsLastSpoilerMarkInTheMessagePageAndInbox() throws Exception {
        long quote = quote();
        long id = sendQuote(quote);
        assertThat(message(bob, id, "").at("/share/quoteText").asString()).isEqualTo("Secret");

        api.call(alice, "PUT", "/api/quotes/" + quote + "/spoiler", null, 204);
        assertThat(message(bob, id, "/anchor").at("/chapterRef/title").asString()).isEmpty();
        assertThat(message(bob, id, "/anchor?reveal=true").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        assertThat(message(alice, id, "/anchor").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);

        assertThat(message(bob, id, "/anchor").at("/chapterRef/title").asString()).isEmpty();
        assertThat(message(bob, id, "/anchor?reveal=true").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        assertThat(message(alice, id, "/anchor").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        var hidden = message(bob, id, "").get("share");
        assertThat(hidden.get("spoiler").asBoolean()).isTrue();
        assertThat(hidden.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(hidden.get("quoteText").asString()).isEqualTo("Secret");
        assertThat(api.get(bob, messages).at("/items/0/share/quoteText").asString()).isEqualTo("Secret");
        long conversation = message(bob, id, "").get("conversationId").asLong();
        assertThat(pushes.payload(new DirectPushEvent(bob.id(), conversation, id)).orElseThrow())
                .containsEntry("previewKind", "HIDDEN").doesNotContainValue("Secret");
        assertThat(api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/share/quoteText").isNull()).isTrue();
        assertThat(message(bob, id, "?reveal=true").at("/share/quoteText").asString()).isEqualTo("Secret");
        assertThat(message(alice, id, "").at("/share/quoteText").asString()).isEqualTo("Secret");
    }

    @Test
    void anUnmarkedQuoteKeepsItsPassageAndPreviewAfterDeletion() throws Exception {
        long quote = quote();
        long id = sendQuote(quote);
        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);

        var plain = message(bob, id, "").get("share");
        assertThat(plain.get("spoiler").asBoolean()).isFalse();
        assertThat(plain.get("quoteText").asString()).isEqualTo("Secret");

        assertThat(message(bob, id, "/anchor").at("/chapterRef/title").asString()).isEqualTo("Chapter");
        assertThat(api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/share/quoteText").asString())
                .isEqualTo("Secret");
    }

    @Test
    void aSharedQuoteSaysThatItsExcerptIsAQuoteAndKeepsTheGuillemetsOfTheAppsAlreadyInstalled() throws Exception {
        long quote = quote();
        long quoted = postForQuote(quote);

        var seen = message(alice, share(alice, quoted, 201).get("id").asLong(), "");
        var plain = message(alice, share(alice, postByCarol("Relu"), 201).get("id").asLong(), "");

        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("« Secret »");
        assertThat(seen.at("/post/quoted").asBoolean()).isTrue();
        assertThat(plain.at("/post/quoted").asBoolean()).isFalse();
    }
}
