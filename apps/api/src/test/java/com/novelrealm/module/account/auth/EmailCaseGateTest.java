package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.platform.security.TokenService;

/** One account per email whatever its case, from registration to the administrator gate (#115). */
@SpringBootTest(properties = "app.admin-emails=owner@case.test")
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class EmailCaseGateTest {

    private static final String OWNER = "owner@case.test";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TokenService tokens;

    @AfterEach
    void deleteTheAccounts() {
        jdbc.sql("DELETE FROM users WHERE lower(email) LIKE '%@case.test'").update();
    }

    @Test
    void aCaseVariantOfAnAdministratorEmailIsRefusedAndNeverReachesTheAdminEndpoints() throws Exception {
        register("Owner", OWNER, "owner-password-1");

        assertThat(register("Mallory", "Owner@Case.TEST", "mallory-password-1").getStatus()).isEqualTo(409);
        assertThat(login("Owner@Case.TEST", "mallory-password-1").getStatus()).isEqualTo(401);
        assertThat(accountsOf(OWNER)).isEqualTo(1);

        String ownerToken = token(login(OWNER, "owner-password-1"));

        assertThat(status(post("/api/admin/works/merge").contentType(MediaType.APPLICATION_JSON)
                .content("{\"keptNovelId\": 1, \"absorbedNovelId\": 1}"), ownerToken)).isEqualTo(400);
    }

    @Test
    void aMemberSignsInWhateverCaseTheyTypeAndIsStoredInLowercase() throws Exception {
        assertThat(register("Reader", "Reader@Case.Test", "reader-password-1").getStatus()).isEqualTo(201);

        assertThat(login("READER@case.test", "reader-password-1").getStatus()).isEqualTo(200);
        assertThat(jdbc.sql("SELECT email FROM users WHERE lower(email) = 'reader@case.test'").query(String.class)
                .single()).isEqualTo("reader@case.test");
    }

    @Test
    void anAccountStoredInAnotherCaseBeforeTheFixKeepsItsTokensAndItsAddress() throws Exception {
        insertLegacyAccount("Legacy@Case.Test");

        assertThat(register("Copycat", "legacy@case.test", "copycat-password-1").getStatus()).isEqualTo(409);
        assertThat(status(get("/api/users/me"), legacyToken("Legacy@Case.Test"))).isEqualTo(200);
        assertThat(status(get("/api/users/me"), legacyToken("legacy@case.test"))).isEqualTo(200);
    }

    /** Nobody takes it over by registering its address, whatever the case, and it has no password to sign in with. */
    @Test
    void anAccountOfTheFormerGoogleSignInKeepsItsAddress() throws Exception {
        Long gina = insertLegacyAccount("Gina@Case.Test");
        jdbc.sql("UPDATE users SET password = NULL, provider = 'GOOGLE' WHERE id = ?").param(gina).update();

        assertThat(register("Copycat", "gina@case.test", "copycat-password-1").getStatus()).isEqualTo(409);
        assertThat(login("gina@case.test", "copycat-password-1").getStatus()).isEqualTo(401);
        assertThat(accountsOf("gina@case.test")).isEqualTo(1);
    }

    @Test
    void theDatabaseRefusesASecondAccountWhoseEmailDiffersOnlyByCase() {
        insertLegacyAccount("Twin@Case.Test");

        assertThat(insertQuietly("twin@case.test")).isFalse();
    }

    private MockHttpServletResponse register(String pseudo, String email, String password) throws Exception {
        String json =
                JsonMapper.shared().writeValueAsString(Map.of("pseudo", pseudo, "email", email, "password", password));

        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse login(String email, String password) throws Exception {
        String json = JsonMapper.shared().writeValueAsString(Map.of("email", email, "password", password));

        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
    }

    private static String token(MockHttpServletResponse login) throws Exception {
        return JsonMapper.shared().readTree(login.getContentAsString()).get("token").asString();
    }

    private int status(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
    }

    /** A token as the API issued it before the fix: its subject is the address in the case the member typed. */
    private String legacyToken(String subject) {
        return tokens.issue(subject, new MockHttpServletResponse());
    }

    private Long insertLegacyAccount(String email) {
        return jdbc.sql("""
                INSERT INTO users (pseudo, email, password, provider, created_at, updated_at)
                VALUES (gen_random_uuid(), :email, 'hash', 'LOCAL', now(), now()) RETURNING id
                """).param("email", email).query(Long.class).single();
    }

    private boolean insertQuietly(String email) {
        try {
            insertLegacyAccount(email);

            return true;
        } catch (DataIntegrityViolationException exception) {
            return false;
        }
    }

    private int accountsOf(String email) {
        return jdbc.sql("SELECT count(*) FROM users WHERE lower(email) = lower(:email)").param("email", email)
                .query(Integer.class).single();
    }
}
