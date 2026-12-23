package com.novelrealm.module.messaging.interaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessageInteractionServiceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;
    private Member bob;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        bob = api.member("Bob");
        api.follow(alice, bob);
        api.follow(bob, alice);
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void onlyAMessageOfTheConversationCanBeHidden() throws Exception {
        String messages = MessagingApiClient.CHATS + "/" + api.open(alice, bob) + "/messages";
        long elsewhere = api.send(alice, api.open(alice, neighbor()), "Elsewhere");

        var refusal = api.call(alice, "DELETE", messages + "/0", null, 404);

        assertThat(refusal.get("code").asString()).isEqualTo("CONVERSATION_UNAVAILABLE");
        api.call(alice, "DELETE", messages + "/" + elsewhere, null, 404);
    }

    @Test
    void hidingAMessageTwiceIsNoFailure() throws Exception {
        long chat = api.open(alice, bob);
        String message = MessagingApiClient.CHATS + "/" + chat + "/messages/" + api.send(alice, chat, "Hello");

        api.call(alice, "DELETE", message, null, 204);
        api.call(alice, "DELETE", message, null, 204);

        assertThat(api.get(bob, message).get("text").asString()).isEqualTo("Hello");
    }

    private Member neighbor() throws Exception {
        Member neighbor = api.member("Neighbor");
        api.follow(neighbor, alice);

        return neighbor;
    }
}
