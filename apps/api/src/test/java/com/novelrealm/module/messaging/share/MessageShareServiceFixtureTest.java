package com.novelrealm.module.messaging.share;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
abstract class MessageShareServiceFixtureTest {

    @LocalServerPort private int port;
    @Autowired JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;
    @Autowired MessagingPushService pushes;

    MessagingApiClient api;
    Member alice;
    Member bob;
    Member carol;
    long novel;
    String messages;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        bob = api.member("Bob");
        carol = api.member("Carol");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, cover_image_url, created_at, updated_at)
                    VALUES ('Book', 'Writer', '/book.jpg', now(), now()) RETURNING id)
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

    long chapter() {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Chapter', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
    }

    long quote() throws Exception {
        long chapter = chapter();
        var selection = Map.of("blockIndex", 0, "startOffset", 0, "endOffset", 6,
                "text", "Secret", "textHash", BlockHashes.of("Secret line"));

        return api.call(alice, "POST", "/api/chapters/" + chapter + "/quotes", selection, 201).get("id").asLong();
    }

    long sendQuote(long quote) throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote);

        return api.call(alice, "POST", messages, body, 201).get("id").asLong();
    }

    long postForQuote(long quote) {
        return jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id)
                SELECT user_id, 'QUOTE', ?, chapter_id, id FROM passage_annotation WHERE id = ? RETURNING id
                """).params(novel, quote).query(Long.class).single();
    }

    long postByCarol(String body) {
        return jdbc.sql("INSERT INTO social_post(author_id, kind, novel_id, body) VALUES (?, 'NOTE', ?, ?) RETURNING id")
                .params(carol.id(), novel, body).query(Long.class).single();
    }

    JsonNode share(Member sender, long post, int expected) throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "POST", "objectId", post);

        return api.call(sender, "POST", messages, body, expected);
    }

    JsonNode message(Member viewer, long id, String query) throws Exception {
        return api.get(viewer, messages + "/" + id + query);
    }
}
