package com.novelrealm.module.messaging.share;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;

class MessageShareServiceForwardTest extends MessageShareServiceFixtureTest {

    @Test
    void aFriendSendsOnlyTheFrozenPassageUnderTheirOwnName() throws Exception {
        long quote = quote();
        var original = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote,
                "text", "Private @" + bob.name(), "mentionedUserIds", List.of(bob.id()), "spoiler", true);
        var source = api.call(alice, "POST", messages, original, 201);
        long id = source.get("id").asLong();
        var anchor = message(bob, id, "/anchor?reveal=true");
        api.call(alice, "DELETE", "/api/quotes/" + quote, null, 204);
        String target = toCarol();
        var request = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "quoteMessageId", id, "text", "For you");

        var sent = api.call(bob, "POST", target, request, 201);
        String copy = target + "/" + sent.get("id").asLong();
        api.call(alice, "DELETE", messages + "/" + id + "/everyone", null, 204);
        var received = api.get(carol, copy + "?reveal=true");

        assertThat(received.get("senderId").asLong()).isEqualTo(bob.id());
        assertThat(received.get("conversationId")).isNotEqualTo(source.get("conversationId"));
        assertThat(received.get("text").asString()).isEqualTo("For you");
        assertThat(received.get("mentions")).isEmpty();
        assertThat(received.get("reply").isNull()).isTrue();
        assertThat(received.get("share")).isEqualTo(source.get("share"));
        assertThat(received.at("/share/spoiler").asBoolean()).isTrue();
        assertThat(received.toString()).doesNotContain("Private", alice.name(), "quoteMessageId", "quoteAuthor");
        assertThat(api.get(carol, copy + "/anchor?reveal=true")).isEqualTo(anchor);
        assertThat(api.call(bob, "POST", target, request, 201).get("id")).isEqualTo(sent.get("id"));
        refuse(target, id);
    }

    @Test
    void neitherAnOutsiderNorAParticipantWhoHidTheMessageCanSendItsCard() throws Exception {
        long id = sendQuote(quote());
        String target = toCarol();

        api.call(carol, "POST", target, forward(id), 404);
        api.call(bob, "DELETE", messages + "/" + id, null, 204);

        assertThat(refuse(target, id).get("code").asString()).isEqualTo("CONVERSATION_UNAVAILABLE");
        assertThat(refuse(target, Long.MAX_VALUE).get("code").asString()).isEqualTo("CONVERSATION_UNAVAILABLE");
    }

    @Test
    void aDeclinedRequestNoLongerGrantsAccessToItsCard() throws Exception {
        String chat = MessagingApiClient.CHATS + "/" + api.open(alice, carol);
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote());
        long id = api.call(alice, "POST", chat + "/messages", body, 201).get("id").asLong();
        api.call(carol, "DELETE", chat + "/request", null, 204);
        api.follow(bob, carol);
        String target = MessagingApiClient.CHATS + "/" + api.open(carol, bob) + "/messages";

        api.call(carol, "POST", target, forward(id), 404);
    }

    @Test
    void aBlockInEitherDirectionClosesTheSourceEvenWhenTheHistoryRemainsForReports() throws Exception {
        long id = sendQuote(quote());
        String target = toCarol();
        api.call(alice, "PUT", "/api/me/blocks/" + bob.id(), null, 204);

        refuse(target, id);
        api.call(alice, "DELETE", "/api/me/blocks/" + bob.id(), null, 204);
        api.call(bob, "PUT", "/api/me/blocks/" + alice.id(), null, 204);
        refuse(target, id);
    }

    @Test
    void aRemovedMessageCannotLendThePrintKeptForModeration() throws Exception {
        long id = sendQuote(quote());
        String target = toCarol();
        jdbc.sql("UPDATE dm_message SET removed_at = now() WHERE id = ?").param(id).update();

        refuse(target, id);
        assertThat(jdbc.sql("SELECT print_id FROM dm_message WHERE id = ?").param(id).query(Long.class).single()).isPositive();
    }

    @Test
    void aMessageWithoutItsOwnPrintCannotSupplyACard() throws Exception {
        long post = postForQuote(quote());
        long text = api.send(alice, api.open(alice, bob), "Hi");
        var published = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "quotePostId", post);
        long link = api.call(alice, "POST", messages, published, 201).get("id").asLong();
        String target = toCarol();

        refuse(target, text);
        refuse(target, link);
        refuse(target, share(alice, post, 201).get("id").asLong());
    }

    @Test
    void aMessageCannotBeMixedWithAnotherSourceOrAnotherKind() throws Exception {
        long id = sendQuote(quote());

        for (String field : List.of("objectId", "printId", "quotePostId")) {
            var mixed = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "quoteMessageId", id, field, 1);
            api.call(bob, "POST", messages, mixed, 400);
        }

        api.call(bob, "POST", messages, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT",
                "text", "Hello", "quoteMessageId", id), 400);
        api.call(bob, "POST", messages, forward(0), 400);
    }

    @Test
    void aResendStillUsesTheRecipientsRequestLimitAndCannotSwitchSourcesOnRetry() throws Exception {
        long id = sendQuote(quote());
        String request = MessagingApiClient.CHATS + "/" + api.open(bob, carol) + "/messages";
        var first = forward(id);

        api.call(bob, "POST", request, first, 201);
        var retry = Map.of("clientId", first.get("clientId"), "kind", "QUOTE", "quoteMessageId", id + 1);

        assertThat(api.call(bob, "POST", request, retry, 409).get("code").asString()).isEqualTo("MESSAGE_KEY_REUSED");
        assertThat(api.call(bob, "POST", request, forward(id), 409).get("code").asString()).isEqualTo("REQUEST_NOT_ACCEPTED");
        assertThat(api.get(carol, request).get("items").size()).isOne();
    }

    @Test
    void aForwardCountsAgainstTheSendersMessageLimitAndHonoursDestinationBlocks() throws Exception {
        long id = sendQuote(quote());
        String target = toCarol();
        jdbc.sql("""
                INSERT INTO community_usage(user_id, action, used, resets_at)
                VALUES (?, 'MESSAGE', 100000, now() + interval '1 minute')
                """).param(bob.id()).update();

        api.call(bob, "POST", target, forward(id), 429);
        api.call(carol, "PUT", "/api/me/blocks/" + bob.id(), null, 204);
        api.call(bob, "POST", target, forward(id), 403);
    }

    private Map<String, Object> forward(long id) {
        return Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "quoteMessageId", id);
    }

    private String toCarol() throws Exception {
        api.follow(carol, bob);

        return MessagingApiClient.CHATS + "/" + api.open(bob, carol) + "/messages";
    }

    private JsonNode refuse(String target, long id) throws Exception {
        return api.call(bob, "POST", target, forward(id), 404);
    }
}
