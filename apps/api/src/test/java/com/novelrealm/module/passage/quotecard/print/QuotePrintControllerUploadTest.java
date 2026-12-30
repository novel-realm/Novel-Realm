package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

abstract class QuotePrintControllerUploadTest extends QuotePrintControllerFixtureTest {

    static final String CHATS = "/api/messaging/conversations";
    static final String POSTS = "/api/social/posts";
    static final String RECIPE = """
            {"schema":3, "ratio":"4:5", "look":%s, "picture":{"source":"photo","panX":42,"zoom":35},
             "words":{"rewrite":"Déjà vu 中文","marks":[{"start":0,"end":4,"pen":"new-pen"}],"unmarked":false},
             "credits":{"note":"Note","author":false,"reader":false,"title":true,"chapter":true},
             "moved":{"textX":12,"textY":25,"creditX":-70,"creditY":-15}}
            """.formatted(LOOK);

    @Autowired private QuotePrintCleanupService cleanup;

    JsonNode upload(String recipe, boolean current) throws Exception {
        return exchange(form(recipe, image("jpg", 1080, 1350), current)
                .file(new MockMultipartFile("photo", "photo.png", MediaType.IMAGE_PNG_VALUE, image("png", 16, 16))), owner, 200);
    }

    /** A reader has the image and its recipe. The whole photo behind it stays with its author. */
    static JsonNode shared(JsonNode print) {
        assertThat(print.get("photoUrl").isString()).isTrue();

        return ((ObjectNode) print.deepCopy()).putNull("photoUrl");
    }

    MockMultipartHttpServletRequestBuilder form(String recipe, byte[] image, boolean current) {
        return form(recipe, new MockMultipartFile("image", "test.jpg", MediaType.IMAGE_JPEG_VALUE, image), current);
    }

    MockMultipartHttpServletRequestBuilder form(String recipe, MockMultipartFile image, boolean current) {
        var form = multipart("/api/quotes/" + quote + "/card/prints");
        form.file(new MockMultipartFile("recipe", "", MediaType.APPLICATION_JSON_VALUE, recipe.getBytes(StandardCharsets.UTF_8)));
        form.file(image);
        form.param("current", Boolean.toString(current));

        return form;
    }

    void expire() {
        jdbc.sql("UPDATE quote_print SET created_at = now() - interval '2 days' WHERE owner_id = ?").param(users.getFirst()).update();
        cleanup.sweep();
    }

    String conversation() throws Exception {
        exchange(put("/api/me/following/" + users.getFirst()), stranger, 200);
        var chat = json(owner, CHATS, Map.of("memberId", users.getLast()), 200);

        return CHATS + "/" + chat.get("id").asLong();
    }

    String sendQuote() throws Exception {
        String messages = conversation() + "/messages";
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "QUOTE", "objectId", quote);

        return messages + "/" + json(owner, messages, body, 201).get("id").asLong();
    }
}
