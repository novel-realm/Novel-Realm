package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class CurrentCardServiceIntegrationTest extends QuotePrintControllerUploadTest {

    @Test
    void retryingAfterALostAnswerLeavesTheOtherPhonesLaterSaveInPlace() throws Exception {
        var first = save("one", RECIPE, 200);
        var second = save("two", RECIPE.replace("sea", "sky"), 200);

        assertThat(save("one", RECIPE, 200)).isEqualTo(first);
        assertThat(current()).isEqualTo(second);
        assertThat(save("one", RECIPE.replace("sea", "sky"), 409).get("code").asString()).isEqualTo("REQUEST_CONFLICT");

        assertThat(save("three", RECIPE, 200).get("id")).isEqualTo(first.get("id"));
        assertThat(current().get("id")).isEqualTo(first.get("id"));
        assertThat(jdbc.sql("SELECT count(*) FROM quote_print WHERE quote_id = ?")
                .param(quote).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void selectingAnEarlierPrintAgainKeepsItsCreationDateAndOrdersTheSaveAfterItsReplacement() throws Exception {
        var first = save("one", RECIPE, 200);
        var second = save("two", RECIPE.replace("sea", "sky"), 200);

        var restored = save("three", RECIPE, 200);

        assertThat(restored.get("id")).isEqualTo(first.get("id"));
        assertThat(restored.get("createdAt")).isEqualTo(first.get("createdAt"));
        assertThat(restored.hasNonNull("selectedAt")).isTrue();
        assertThat(Instant.parse(restored.get("selectedAt").asString()))
                .isAfter(Instant.parse(second.get("createdAt").asString()));
        assertThat(current()).isEqualTo(restored);
    }

    private JsonNode current() throws Exception {
        return exchange(get("/api/me/quotes"), owner, 200).at("/content/0/print");
    }

    private JsonNode save(String key, String recipe, int expected) throws Exception {
        var request = form(recipe, image("jpg", 1080, 1350), true).header("Idempotency-Key", key);

        return exchange(request, owner, expected);
    }
}
