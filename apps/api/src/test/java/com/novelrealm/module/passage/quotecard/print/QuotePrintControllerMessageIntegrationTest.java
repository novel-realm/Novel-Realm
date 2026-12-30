package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import com.novelrealm.module.messaging.stream.MessagingEvent;

@RecordApplicationEvents
class QuotePrintControllerMessageIntegrationTest extends QuotePrintControllerUploadTest {

    @Test
    void anExplicitPrintCanLeaveInAMessageWithoutBecomingTheCard() throws Exception {
        var print = upload(RECIPE, false);
        String messages = conversation() + "/messages";
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote, "printId", print.get("id").asLong());
        var sent = json(owner, messages, body, 201);
        String message = messages + "/" + sent.get("id").asLong();

        assertThat(exchange(get("/api/me/quotes"), owner, 200).at("/content/0/print").isMissingNode()).isTrue();
        assertThat(sent.at("/share/print")).isEqualTo(print);

        exchange(put("/api/quotes/" + quote + "/spoiler"), owner, 204);
        assertThat(exchange(get(CHATS), stranger, 200).toString()).doesNotContain("imageUrl", "new-pen", "Déjà");

        exchange(delete("/api/quotes/" + quote), owner, 204);
        assertThat(json(owner, messages, body, 201).get("id")).isEqualTo(sent.get("id"));
        assertThat(exchange(get(message + "?reveal=true"), stranger, 200).at("/share/print")).isEqualTo(shared(print));

        exchange(delete("/api/users/me"), owner, 204);
        checkRetainedMessage(message, print);
    }

    private void checkRetainedMessage(String message, JsonNode print) throws Exception {
        assertThat(exchange(get(message + "?reveal=true"), stranger, 200).at("/share/print")).isEqualTo(shared(print));
        assertThat(stored(print.get("imageUrl").asString())).exists();
        assertThat(stored(print.get("photoUrl").asString())).doesNotExist();
        assertThat(jdbc.sql("SELECT count(photo_url) FROM quote_print WHERE owner_id = ?").param(users.getFirst())
                .query(Long.class).single()).isZero();
        assertThat(exchange(get(message + "/anchor?reveal=true"), stranger, 200).at("/textHash").asString()).isEqualTo("hash");
    }

    @Test
    void aBlockTakesTheCardFromTheFriendAndLeavesTheChapterAsItWasWritten() throws Exception {
        upload(RECIPE, true);
        String message = sendQuote();
        var before = (ObjectNode) exchange(get(message), stranger, 200).get("share");

        exchange(put("/api/me/blocks/" + users.getLast()), owner, 204);

        assertThat(before.get("print").isObject()).isTrue();
        assertThat(exchange(get(message), stranger, 200).get("share")).isEqualTo(before.without("print"));
    }

    @Test
    void withdrawingAPostRefreshesBothReadersEvenAfterTheLinkWasRead(@Autowired ApplicationEvents events) throws Exception {
        var image = upload(RECIPE, true);
        var post = json(owner, POSTS, Map.of("quoteId", quote), 201).get("id").asLong();
        String chat = conversation();
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "POST", "objectId", post);
        long id = json(owner, chat + "/messages", body, 201).get("id").asLong();
        String message = chat + "/messages/" + id;
        exchange(put(chat + "/read").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("messageId", id))), stranger, 204);
        assertThat(exchange(get(message), stranger, 200).at("/post/post/content/print")).isEqualTo(shared(image));
        events.clear();

        exchange(delete(POSTS + "/" + post), owner, 204);

        assertThat(events.stream(MessagingEvent.class).filter(event -> event.kind() == MessagingEvent.EventKind.UPDATED
                && Long.valueOf(id).equals(event.messageId())).map(MessagingEvent::recipient))
                .containsExactlyInAnyOrderElementsOf(users);
        var withdrawn = exchange(get(message + "?reveal=true"), stranger, 200);
        assertThat(withdrawn.at("/post/available").asBoolean()).isFalse();
        assertThat(withdrawn.toString()).doesNotContain(image.get("imageUrl").asString(), "new-pen");
    }
}
