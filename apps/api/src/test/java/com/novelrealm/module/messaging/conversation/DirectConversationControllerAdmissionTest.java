package com.novelrealm.module.messaging.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.social.follow.MemberFollowControllerIntegrationTest.SocialMembers;
import com.novelrealm.module.social.follow.MemberFollowControllerIntegrationTest.SocialMembers.Member;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class DirectConversationControllerAdmissionTest {

    private static final String CHATS = "/api/messaging/conversations";
    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    private SocialMembers members;
    private Member alice;
    private Member bob;

    @BeforeEach
    void prepare() {
        members = new SocialMembers(jdbc, mvc);
        alice = members.member("Alice");
        bob = members.member("Bob");
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(alice.id()).update();
    }

    @AfterEach
    void clean() {
        members.clean();
    }

    @Test
    void admissionChecksAcceptedFollowsAgainAtSendTimeEvenWhenBothMembersAreMuted() throws Exception {
        members.makePrivate(bob);
        members.restrict(alice, bob, "MUTE");
        members.restrict(bob, alice, "MUTE");
        members.follow(alice, bob, "REQUESTED");
        var target = Map.of("memberId", bob.id());
        submit(alice, CHATS, target, 403);
        members.call(bob, "PUT", "/api/me/follow-requests/" + alice.id() + "/accept", 204);
        String chat = CHATS + "/" + submit(alice, CHATS, target, 200).get("id").asLong();
        members.call(alice, "DELETE", "/api/me/following/" + bob.id(), 204);
        var message = Map.of("kind", "TEXT", "text", "Hello", "clientId", UUID.randomUUID());
        submit(alice, chat + "/messages", message, 403);

        assertThat(members.get(bob, chat).get("status").asString()).isEqualTo("DRAFT");
        members.follow(alice, bob);
        members.follow(bob, alice);
        submit(alice, chat + "/messages", message, 201);
        assertThat(members.get(bob, chat).get("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void onlyTheOwnerCanShareAQuoteAndARetryKeepsTheOriginalExcerptAfterDeletion() throws Exception {
        long novel = jdbc.sql("""
                WITH n AS (INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM n RETURNING novel_id
                """).query(Long.class).single();

        try {
            long quote = quote(novel);
            members.follow(bob, alice);
            String chat = CHATS + "/" + submit(alice, CHATS, Map.of("memberId", bob.id()), 200).get("id").asLong();
            var message = Map.of("kind", "QUOTE", "objectId", quote, "clientId", UUID.randomUUID());
            submit(bob, chat + "/messages", message, 404);
            assertThat(members.get(alice, chat).get("status").asString()).isEqualTo("DRAFT");
            var sent = submit(alice, chat + "/messages", message, 201);
            assertThat(sent.at("/share/quoteText").asString()).isEqualTo("Secret");
            assertThat(sent.at("/share/blockIndex").asInt()).isEqualTo(2);
            members.call(alice, "DELETE", "/api/quotes/" + quote, 204);
            var retry = submit(alice, chat + "/messages", message, 201);
            assertThat(retry.get("id")).isEqualTo(sent.get("id"));
            assertThat(retry.at("/share/quoteText").asString()).isEqualTo("Secret");
        } finally {
            Works.remove(jdbc, List.of(novel));
        }
    }

    private long quote(long novel) {
        return jdbc.sql("""
                WITH chapter AS (
                    INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                    SELECT novel_id, id, 1, 'Chapter', now(), '/c/1' FROM novel_editions WHERE novel_id = ? RETURNING id)
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, quoted_text, created_at)
                SELECT id, ?, 2, 'hash', 0, 6, 'QUOTE', 'Secret', now() FROM chapter RETURNING id
                """).params(novel, alice.id()).query(Long.class).single();
    }

    private JsonNode submit(Member member, String path, Object body, int expected) throws Exception {
        byte[] response = mvc.perform(post(path).with(user(member.email())).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(body)))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsByteArray();

        return JSON.readTree(response);
    }
}
