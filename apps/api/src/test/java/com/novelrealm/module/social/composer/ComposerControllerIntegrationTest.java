package com.novelrealm.module.social.composer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;

/** What the composer reads as it opens. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class ComposerControllerIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private long reader;
    private String email;

    @BeforeEach
    void signUp() {
        email = "composer" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        reader = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(email.substring(0, email.indexOf('@')), email).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id = ?").param(reader).update();
    }

    @Test
    void anAppAlreadyInstalledStillReceivesTheFieldsOfTheSuggestionsEmpty() throws Exception {
        JsonNode context = read("/api/social/composer");

        assertThat(context.get("termsAccepted").asBoolean()).isFalse();
        assertThat(context.get("imagesAllowed").asBoolean()).isTrue();
        assertThat(context.properties()).extracting(field -> field.getKey())
                .contains("chapter", "quote", "finished");
        assertThat(context.get("chapter").isNull()).isTrue();
        assertThat(context.get("quote").isNull()).isTrue();
        assertThat(context.get("finished").isNull()).isTrue();
    }

    private JsonNode read(String path) throws Exception {
        String body = mvc.perform(get(path).with(user(email))).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return JsonMapper.shared().readTree(body);
    }
}
