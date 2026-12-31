package com.novelrealm.module.messaging.composition;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class MessageContentValidatorTest {

    @Test
    void anInstalledClientsTextAndGifStillMatchTheirStoredReceipts() {
        var text = new DirectMessageRequest(UUID.randomUUID(), MessageKind.TEXT, " Hi ", null, null, null,
                null, null, null, null, List.of(2L, 1L, 2L), null, null, null, null);
        var gif = new DirectMessageRequest(UUID.randomUUID(), MessageKind.GIF, null, "https://media.klipy.com/book.gif",
                null, "book", 320, 240, null, null, null, false, null, null, null);

        assertThat(MessageContentValidator.from(text).fingerprint(42))
                .isEqualTo("1ea5fc22203ee0c341118d7191973e08e798e4d8911316b27df6b6cec2f116fe");
        assertThat(MessageContentValidator.from(gif).fingerprint(42))
                .isEqualTo("906323d06b58d6a3221d0dd1cbc239a8e74075812465eb6515ea5292cdc38f26");
    }

    @Test
    void aRetryKeepsThePrintItSent() {
        var key = UUID.randomUUID();
        var first = new DirectMessageRequest(key, MessageKind.QUOTE, null, null, null, null,
                null, null, 19L, null, null, null, 1L, null, null);
        var other = new DirectMessageRequest(key, MessageKind.QUOTE, null, null, null, null,
                null, null, 19L, null, null, null, 2L, null, null);

        assertThat(MessageContentValidator.from(first).fingerprint(42))
                .isNotEqualTo(MessageContentValidator.from(other).fingerprint(42));
    }
}
