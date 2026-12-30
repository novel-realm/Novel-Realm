package com.novelrealm.module.passage.quotecard.android115;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

import com.novelrealm.module.passage.quotecard.print.QuotePrintControllerFixtureTest;

class QuoteCardControllerIntegrationTest extends QuotePrintControllerFixtureTest {

    @Test
    void theOwnerKeepsTheDesignWhichTheCollectionReturnsAndNobodyElseMayChangeIt() throws Exception {
        JsonNode saved = put(owner, design(Map.of()), 200);
        put(stranger, design(Map.of()), 404);

        assertThat(saved.at("/design/look/template").asString()).isEqualTo("FENETRE");
        assertThat(saved.at("/design/layout/0/layer").asString()).isEqualTo("TITLE");
        JsonNode listed = exchange(request(HttpMethod.GET, "/api/me/quotes"), owner, 200).at("/content/0");
        assertThat(listed.at("/card/design/ratio").asString()).isEqualTo("STORY");
        assertThat(listed.get("novelAuthor").asString()).isEqualTo("Iris Vey");
    }

    @Test
    void aDesignThatDoesNotFitItsQuoteIsRefusedWithItsReason() throws Exception {
        List<Map<String, Integer>> four = List.of(range(0, 2), range(3, 5), range(6, 8), range(9, 11));
        Map<String, Object> zoom = Map.of("source", "COVER", "zoom", 3);
        Map<String, Object> title = Map.of("layer", "TITLE", "x", 0.5, "y", 0.2, "scale", 1);

        assertViolation(put(owner, design(Map.of("marks", four)), 400), "QUOTE_CARD_TOO_MANY_MARKS");
        assertViolation(put(owner, design(Map.of("picture", zoom)), 400), "QUOTE_CARD_INVALID_PICTURE");
        assertError(put(owner, design(Map.of("layout", List.of(title, title))), 400), "QUOTE_CARD_INVALID_LAYOUT");
        assertError(put(owner, design(Map.of("rewrite", "é".repeat(600))), 400), "QUOTE_CARD_LONG_REWRITE");
        assertError(put(owner, design(Map.of("kept", range(4, 400))), 400), "QUOTE_CARD_INVALID_PASSAGE");
    }

    @Test
    void thePhotoIsReencodedReplacedAndDeletedWithTheCoverOrTheQuote() throws Exception {
        photo(409);
        put(owner, design(Map.of("picture", Map.of("source", "PHOTO", "zoom", 1))), 200);

        String first = photo(200).get("photoUrl").asString();
        assertThat(first).startsWith("/uploads/quote-cards/").endsWith(".jpg");
        assertThat(Files.readAllBytes(stored(first))).startsWith((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
        String second = photo(200).get("photoUrl").asString();
        assertThat(stored(first)).doesNotExist();

        assertThat(put(owner, design(Map.of()), 200).get("photoUrl").isNull()).isTrue();
        assertThat(stored(second)).doesNotExist();
        put(owner, design(Map.of("picture", Map.of("source", "PHOTO", "zoom", 1))), 200);
        String third = photo(200).get("photoUrl").asString();
        exchange(request(HttpMethod.DELETE, "/api/quotes/" + quote), owner, 204);
        assertThat(stored(third)).doesNotExist();
    }

    private static void assertViolation(JsonNode response, String code) {
        assertError(response, "VALIDATION_FAILED");
        assertError(response.at("/violations/0"), code);
    }

    private static void assertError(JsonNode response, String code) {
        assertThat(response.at("/code").asString()).isEqualTo(code);
        assertThat(response.at("/args").toString()).isEqualTo("{}");
    }

    private Map<String, Object> design(Map<String, Object> changes) {
        Map<String, Object> design = new HashMap<>(Map.of(
                "schema", 2,
                "look", Map.of("template", "FENETRE", "tint", "AUTO"),
                "ratio", "STORY",
                "picture", Map.of("source", "COVER", "focusX", 0.4, "zoom", 1.2),
                "signature", Map.of("chapterTitle", true, "author", false, "reader", true),
                "kept", range(3, 14),
                "marks", List.of(range(3, 6)),
                "layout", List.of(Map.of("layer", "TITLE", "x", 0.5, "y", 0.1, "scale", 1.4))));
        design.putAll(changes);

        return design;
    }

    private static Map<String, Integer> range(int start, int end) {
        return Map.of("start", start, "end", end);
    }

    private JsonNode put(String email, Object design, int expected) throws Exception {
        var builder = request(HttpMethod.PUT, "/api/quotes/" + quote + "/card")
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(design));

        return exchange(builder, email, expected);
    }

    private JsonNode photo(int expected) throws Exception {
        var image = new MockMultipartFile("image", "photo.png", MediaType.IMAGE_PNG_VALUE, image("png", 64, 48));
        var builder = multipart(HttpMethod.PUT, "/api/quotes/" + quote + "/card/photo").file(image);

        return exchange(builder, owner, expected);
    }
}
