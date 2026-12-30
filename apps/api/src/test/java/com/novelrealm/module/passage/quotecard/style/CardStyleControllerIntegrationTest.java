package com.novelrealm.module.passage.quotecard.style;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.passage.quotecard.print.QuotePrintControllerFixtureTest;

class CardStyleControllerIntegrationTest extends QuotePrintControllerFixtureTest {

    private static final String STYLES = "/api/card-styles";

    @Test
    void choosingAnotherDefaultKeepsBothStylesAndOnlyOneStartsTheNextCard() throws Exception {
        var first = create("First", true);
        var next = create("Next", true);
        String path = STYLES + "/" + first.get("id").asLong();

        assertThat(next.at("/look/voice").asString()).isEqualTo("new-font");
        assertThat(next.get("painting").asString()).isEqualTo("t2");

        var styles = exchange(get(STYLES), owner, 200);
        assertThat(styles.get(0).get("first").asBoolean()).isTrue();
        assertThat(styles.get(1).get("first").asBoolean()).isFalse();

        var patch = Map.of("name", "Midnight", "first", true);
        exchange(patch(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(patch)), owner, 200);
        var updated = exchange(get(STYLES), owner, 200);

        assertThat(updated.get(0).get("first").asBoolean()).isFalse();
        assertThat(updated.get(1).get("first").asBoolean()).isTrue();
        assertThat(updated.get(1).get("name").asString()).isEqualTo("Midnight");
    }

    @Test
    void onlyTheOwnerCanReadChangeOrDeleteTheirStyles() throws Exception {
        var first = create("First", true);
        create("Next", false);
        String path = STYLES + "/" + first.get("id").asLong();
        var patch = Map.of("name", "Midnight", "first", false);

        assertThat(exchange(get(STYLES), stranger, 200).isEmpty()).isTrue();
        exchange(patch(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(patch)), stranger, 404);
        exchange(delete(path), stranger, 204);
        assertThat(exchange(get(STYLES), owner, 200).get(1)).isEqualTo(first);

        exchange(delete(path), owner, 204);
        assertThat(exchange(get(STYLES), owner, 200).size()).isOne();

        exchange(delete("/api/users/me"), owner, 204);
        assertThat(jdbc.sql("SELECT id FROM card_style WHERE owner_id = ?").param(users.getFirst())
                .query(Long.class).list()).isEmpty();
    }

    @Test
    void twoPhonesWithOneKeyCreateOneStyleAndARetryCannotRestoreADeletion() throws Exception {
        UUID key = UUID.randomUUID();
        var request = Map.of("name", "First", "clientId", key, "look", JSON.readTree(LOOK), "first", false);
        var task = (Callable<JsonNode>) () -> json(owner, STYLES, request, 200);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(task);
            var second = pool.submit(task);

            assertThat(second.get()).isEqualTo(first.get());
        }

        var list = exchange(get(STYLES), owner, 200);
        assertThat(list.size()).isOne();
        json(owner, STYLES, Map.of("name", "Other", "look", JSON.readTree(LOOK), "clientId", key, "first", false), 409);
        exchange(delete(STYLES + "/" + list.at("/0/id").asLong()), owner, 204);
        json(owner, STYLES, request, 410);
        assertThat(exchange(get(STYLES), owner, 200).isEmpty()).isTrue();
    }

    @Test
    void retryingAStyleChangeKeepsTheLaterNameAndDefaultFromTheOtherPhone() throws Exception {
        var style = create("First", false);
        String path = STYLES + "/" + style.get("id").asLong();
        var edit = Map.of("name", "Aurora", "first", true, "clientId", UUID.randomUUID());
        var later = Map.of("name", "Moonrise", "first", false);

        exchange(patch(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(edit)), owner, 200);
        var current = exchange(patch(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(later)), owner, 200);
        var replay = exchange(patch(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(edit)), owner, 200);

        assertThat(replay).isEqualTo(current);
        assertThat(exchange(get(STYLES), owner, 200).get(0)).isEqualTo(current);
    }

    @Test
    void theNameAndNumberOfStylesAreBoundedPerMember() throws Exception {
        var look = JSON.readTree(LOOK);
        json(owner, STYLES, Map.of("name", "a".repeat(25), "look", look, "first", false), 400);
        json(owner, STYLES, Map.of("name", "   ", "look", look, "first", false), 400);
        var first = create("a".repeat(24), false);

        jdbc.sql("""
                INSERT INTO card_style (owner_id, name, look)
                SELECT ?, 'Name', cast(? AS jsonb) FROM generate_series(1, 59)
                """).params(users.getFirst(), LOOK).update();
        var failure = json(owner, STYLES, Map.of("name", "One more", "look", look, "first", false), 409);

        assertThat(failure.get("code").asString()).isEqualTo("CARD_STYLE_LIMIT");
        assertThat(exchange(get(STYLES), owner, 200).size()).isEqualTo(60);
        assertThat(first.get("name").asString()).hasSize(24);
        assertThat(json(stranger, STYLES, Map.of("name", "Free", "look", look, "first", false), 200)
                .get("name").asString()).isEqualTo("Free");
    }

    private JsonNode create(String name, boolean first) throws Exception {
        return json(owner, STYLES, Map.of("name", name, "look", JSON.readTree(LOOK), "painting", "t2", "first", first), 200);
    }
}
