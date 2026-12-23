package com.novelrealm.module.messaging.sending;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;

/** The mentions of a private message, from the text its author wrote. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessageWriterServiceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;
    private Member marc;
    private String messages;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        marc = api.member("Marc");
        Member elodie = api.member("Elodie");
        api.follow(elodie, alice);
        messages = MessagingApiClient.CHATS + "/" + api.open(alice, elodie) + "/messages";
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void aMemberWhoBlockedTheSenderStaysPlainTextAndTheMessageLeaves() throws Exception {
        api.call(marc, "PUT", "/api/me/blocks/" + alice.id(), null, 204);

        JsonNode sent = send("Ask @" + marc.name(), List.of(marc.id()));

        assertThat(sent.get("text").asString()).isEqualTo("Ask @" + marc.name());
        assertThat(sent.get("mentions").size()).isZero();
    }

    @Test
    void anEditKeepsTheMessageWhenAMentionBecameImpossible() throws Exception {
        long id = send("Ask Marc", List.of()).get("id").asLong();
        api.call(marc, "PUT", "/api/me/blocks/" + alice.id(), null, 204);

        JsonNode edited = edit(id, "Ask @" + marc.name(), List.of(marc.id()));

        assertThat(edited.get("text").asString()).isEqualTo("Ask @" + marc.name());
        assertThat(edited.get("mentions").size()).isZero();
    }

    @Test
    void onlyAMemberTheTextNamesIsLinked() throws Exception {
        JsonNode sent = send("Nobody is named here", List.of(marc.id()));

        assertThat(sent.get("mentions").size()).isZero();
    }

    @Test
    void aMentionKeepsTheNameAsItWasWrittenOnceTheMemberRenames() throws Exception {
        long id = send("Ask @" + marc.name(), List.of(marc.id())).get("id").asLong();
        rename("Marcus");

        JsonNode mention = api.get(alice, messages + "/" + id).at("/mentions/0");

        assertThat(mention.get("handle").asString()).isEqualTo(marc.name());
        assertThat(mention.get("pseudo").asString()).startsWith("Marcus");
    }

    @Test
    void anEditKeepsAnUnchangedMentionEvenWhenTheAppNoLongerNamesIt() throws Exception {
        long id = send("Ask @" + marc.name(), List.of(marc.id())).get("id").asLong();
        rename("Marcus");

        JsonNode edited = edit(id, "Please ask @" + marc.name(), List.of());

        assertThat(edited.at("/mentions/0/id").asLong()).isEqualTo(marc.id());
        assertThat(edited.at("/mentions/0/handle").asString()).isEqualTo(marc.name());
    }

    @Test
    void aMentionTakenOutOfTheTextIsUnlinkedAndTheMemberCanBePickedUnderTheirNewName() throws Exception {
        long id = send("Ask @" + marc.name(), List.of(marc.id())).get("id").asLong();
        String renamed = rename("Marcus");

        assertThat(edit(id, "Ask nobody", List.of()).get("mentions").size()).isZero();

        JsonNode again = edit(id, "Ask @" + renamed, List.of(marc.id()));

        assertThat(again.at("/mentions/0/handle").asString()).isEqualTo(renamed);
    }

    private JsonNode send(String text, List<Long> mentioned) throws Exception {
        return api.call(alice, "POST", messages, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", text,
                "mentionedUserIds", mentioned), 201);
    }

    private JsonNode edit(long id, String text, List<Long> mentioned) throws Exception {
        return api.call(alice, "PATCH", messages + "/" + id, Map.of("text", text, "mentionedUserIds", mentioned), 200);
    }

    private String rename(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
        jdbc.sql("UPDATE users SET pseudo = ? WHERE id = ?").params(pseudo, marc.id()).update();

        return pseudo;
    }
}
