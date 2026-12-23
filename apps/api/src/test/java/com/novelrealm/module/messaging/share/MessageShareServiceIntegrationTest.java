package com.novelrealm.module.messaging.share;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessageShareServiceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;
    private Member bob;
    private Member carol;
    private long novel;
    private String messages;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        bob = api.member("Bob");
        carol = api.member("Carol");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        api.follow(bob, alice);
        messages = MessagingApiClient.CHATS + "/" + api.open(alice, bob) + "/messages";
    }

    @AfterEach
    void clean() {
        api.clean();
        Works.remove(jdbc, List.of(novel));
    }

    @Test
    void aSharedPostShowsItsAuthorExcerptImageAndBookToBothMembers() throws Exception {
        long post = post(carol, "Ce chapitre   m'a\nretourné.", null);
        jdbc.sql("""
                INSERT INTO social_media(owner_id, post_id, position, url, width, height, colour)
                VALUES (?, ?, 0, '/uploads/a.jpg', 800, 600, 0)
                """).params(carol.id(), post).update();

        var sent = share(alice, post, 201);
        var seen = message(bob, sent.get("id").asLong(), "");

        assertThat(sent.get("kind").asString()).isEqualTo("POST");
        assertThat(seen.at("/post/available").asBoolean()).isTrue();
        assertThat(seen.at("/post/author/pseudo").asString()).isEqualTo(carol.name());
        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("Ce chapitre m'a retourné.");
        assertThat(seen.at("/post/thumbnailUrl").asString()).isEqualTo("/uploads/a.jpg");
        assertThat(seen.at("/post/bookTitle").asString()).isEqualTo("Book");
        assertThat(seen.get("share").isNull()).isTrue();
    }

    @Test
    void aPostOutOfTheReadersReachIsUnavailableWithoutItsContent() throws Exception {
        long post = post(carol, "Privé", null);
        api.follow(alice, carol);
        api.call(carol, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);
        long id = share(alice, post, 201).get("id").asLong();

        var hidden = message(bob, id, "");

        assertThat(hidden.at("/post/available").asBoolean()).isFalse();
        assertThat(hidden.at("/post/postId").asLong()).isEqualTo(post);
        assertThat(hidden.at("/post/author").isNull()).isTrue();
        assertThat(hidden.at("/post/excerpt").isNull()).isTrue();
        assertThat(message(alice, id, "").at("/post/excerpt").asString()).isEqualTo("Privé");
        share(bob, post, 404);
    }

    @Test
    void aBlockedTakenDownOrDeletedPostIsUnavailable() throws Exception {
        long blocked = share(alice, post(carol, "Bloqué", null), 201).get("id").asLong();
        long post = post(carol, "Retiré", null);
        long takenDown = share(alice, post, 201).get("id").asLong();
        long deleted = share(alice, post(carol, "Supprimé", null), 201).get("id").asLong();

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
    void aVeiledPostStaysVeiledForTheRecipientUntilRevealed() throws Exception {
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Chapter', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        long post = post(carol, "La fin", chapter);
        long id = share(alice, post, 201).get("id").asLong();
        api.call(bob, "PATCH", "/api/me/social-preferences", Map.of("spoilers", "ALWAYS"), 200);

        var veiled = message(bob, id, "");
        var revealed = message(bob, id, "?reveal=true");

        assertThat(veiled.at("/post/spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.at("/post/excerpt").isNull()).isTrue();
        assertThat(veiled.at("/post/author/pseudo").asString()).isEqualTo(carol.name());
        assertThat(veiled.at("/post/bookTitle").asString()).isEqualTo("Book");
        assertThat(revealed.at("/post/excerpt").asString()).isEqualTo("La fin");
        assertThat(message(alice, id, "").at("/post/spoilerHidden").asBoolean()).isFalse();
    }

    @Test
    void aMarkedPostSaysSoOnceOpenToItsReader() throws Exception {
        long marked = post(carol, "Elle survit", null);
        jdbc.sql("UPDATE social_post SET is_spoiler = true WHERE id = ?").param(marked).update();
        long plain = share(alice, post(carol, "Rien", null), 201).get("id").asLong();
        long id = share(alice, marked, 201).get("id").asLong();

        var seen = message(bob, id, "");

        assertThat(seen.at("/post/spoilerHidden").asBoolean()).isFalse();
        assertThat(seen.at("/post/spoiler").asBoolean()).isTrue();
        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("Elle survit");
        assertThat(message(bob, plain, "").at("/post/spoiler").asBoolean()).isFalse();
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
    void deletingTheQuoteKeepsItsLastSpoilerMarkInTheMessagePageAndInbox() throws Exception {
        long quote = quote();
        long id = sendQuote(quote);
        assertThat(message(bob, id, "").at("/share/quoteText").asString()).isEqualTo("Secret");

        api.call(alice, "PUT", "/api/quotes/" + quote + "/spoiler", null, 204);
        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);

        var hidden = message(bob, id, "").get("share");
        assertThat(hidden.get("spoiler").asBoolean()).isTrue();
        assertThat(hidden.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(hidden.get("quoteText").isNull()).isTrue();
        assertThat(api.get(bob, messages).at("/items/0/share/quoteText").isNull()).isTrue();
        assertThat(api.get(bob, MessagingApiClient.CHATS).at("/items/0/lastMessage/share/quoteText").isNull()).isTrue();
        assertThat(message(bob, id, "?reveal=true").at("/share/quoteText").asString()).isEqualTo("Secret");
        assertThat(message(alice, id, "").at("/share/quoteText").asString()).isEqualTo("Secret");
    }

    @Test
    void onlyAnUnknownMarkNeedsThePrecautionaryVeilAfterQuoteDeletion() throws Exception {
        long quote = quote();
        long id = sendQuote(quote);
        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);

        var plain = message(bob, id, "").get("share");
        assertThat(plain.get("spoiler").asBoolean()).isFalse();
        assertThat(plain.get("quoteText").asString()).isEqualTo("Secret");

        jdbc.sql("UPDATE dm_message SET quote_spoiler = NULL WHERE id = ?").param(id).update();

        assertThat(message(bob, id, "").at("/share/quoteText").isNull()).isTrue();
        assertThat(message(bob, id, "?reveal=true").at("/share/quoteText").asString()).isEqualTo("Secret");
    }

    @Test
    void aSharedQuoteSaysThatItsExcerptIsAQuoteAndKeepsTheGuillemetsOfTheAppsAlreadyInstalled() throws Exception {
        long quote = quote();
        long quoted = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id)
                SELECT user_id, 'QUOTE', ?, chapter_id, id FROM passage_annotation WHERE id = ? RETURNING id
                """).params(novel, quote).query(Long.class).single();

        var seen = message(alice, share(alice, quoted, 201).get("id").asLong(), "");
        var plain = message(alice, share(alice, post(carol, "Relu", null), 201).get("id").asLong(), "");

        assertThat(seen.at("/post/excerpt").asString()).isEqualTo("« Secret »");
        assertThat(seen.at("/post/quoted").asBoolean()).isTrue();
        assertThat(plain.at("/post/quoted").asBoolean()).isFalse();
    }

    private long quote() throws Exception {
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Chapter', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        var selection = Map.of("blockIndex", 0, "startOffset", 0, "endOffset", 6,
                "text", "Secret", "textHash", BlockHashes.of("Secret line"));

        return api.call(alice, "POST", "/api/chapters/" + chapter + "/quotes", selection, 201).get("id").asLong();
    }

    private long sendQuote(long quote) throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote);

        return api.call(alice, "POST", messages, body, 201).get("id").asLong();
    }

    private long post(Member author, String body, @Nullable Long chapter) {
        return jdbc.sql("INSERT INTO social_post(author_id, kind, novel_id, chapter_id, body) VALUES (?, 'NOTE', ?, ?, ?) RETURNING id")
                .param(author.id()).param(novel).param(chapter).param(body).query(Long.class).single();
    }

    private JsonNode share(Member sender, long post, int expected) throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "POST", "objectId", post);

        return api.call(sender, "POST", messages, body, expected);
    }

    private JsonNode message(Member viewer, long id, String query) throws Exception {
        return api.get(viewer, messages + "/" + id + query);
    }
}
