package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;

/** One member per pseudo, whatever its case and the spaces around it, even when several take it at the same moment. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class PseudoGateTest {

    private static final Path MIGRATION = Path.of("../../db/migrations/2026-12-22_41_unique_pseudo.sql");
    private static final int MEMBERS = 6;

    @Autowired private MockMvc mvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private JdbcTemplate scripts;
    @Autowired private TransactionTemplate transactions;

    @AfterEach
    void deleteTheAccounts() {
        jdbc.sql("DELETE FROM users WHERE email LIKE '%@pseudo.test'").update();
    }

    @Test
    void aPseudoIsMeasuredComparedAndStoredWithoutTheSpacesAroundIt() throws Exception {
        assertThat(register("  Nora ", "nora").getStatus()).isEqualTo(201);
        assertThat(register("nora", "other").getContentAsString()).contains("PSEUDO_TAKEN");
        assertThat(register("  no  ", "short").getContentAsString()).contains("PSEUDO_LENGTH");

        assertThat(pseudos()).containsExactly("Nora");
    }

    /** Spaces and fillers around it, then marks, joiners and variation selectors inside it and at its end. */
    @ParameterizedTest
    @ValueSource(strings = {"Nora B\u00A0", "Nora B \u3164", "\u2060Nora B", "No\u200Bra B", "No\u200Era B",
            "No\u200Cra B", "No\u034Fra B", "No\u180Era B", "No\u2063ra B", "No\uFE0Fra B", "Nora B\uFE0F",
            "Nora B\u200D", "Nora\u200B\u200D B", "Nora\u00A0B", "Nora\u2009B", "Nora\u3164B", "Nora \u200D B"})
    void aPseudoThatLooksLikeAnotherForWhatItDoesNotShowIsTaken(String lookalike) throws Exception {
        register("Nora B", "nora");

        assertThat(register(lookalike, "other").getContentAsString()).contains("PSEUDO_TAKEN");
        assertThat(pseudos()).containsExactly("Nora B");
    }

    /** A family of two emoji, a heart in colour, a keycap, the flag of Scotland and a Persian word. */
    @ParameterizedTest
    @ValueSource(strings = {"Nora \uD83D\uDC69\u200D\uD83D\uDC67", "Nora \u2764\uFE0F", "Nora 1\uFE0F\u20E3",
            "Nora \uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F",
            "\u0645\u06CC\u200C\u062E\u0648\u0627\u0647\u0645"})
    void aPseudoKeepsTheJoinersItsLettersAreDrawnWith(String pseudo) throws Exception {
        assertThat(register(pseudo, "nora").getStatus()).isEqualTo(201);
        assertThat(pseudos()).containsExactly(pseudo);
    }

    @Test
    void onlyOneOfSeveralRegistrationsAtTheSameMomentTakesThePseudo() throws Exception {
        List<Integer> answers = atOnce(member -> register("Twin", "twin" + member).getStatus());

        assertThat(answers).containsExactlyInAnyOrder(201, 409, 409, 409, 409, 409);
        assertThat(pseudos()).containsExactly("Twin");
    }

    @Test
    void onlyOneOfSeveralProfilesEditedAtTheSameMomentTakesThePseudo() throws Exception {
        for (int member = 0; member < MEMBERS; member++) insert("Reader" + member, "reader" + member);

        List<Integer> answers = atOnce(member -> rename("reader" + member, "Wanted"));

        assertThat(answers).containsExactlyInAnyOrder(200, 409, 409, 409, 409, 409);
        assertThat(pseudos()).containsOnlyOnce("Wanted");
    }

    @Test
    void aRegistrationAndAProfileEditedAtTheSameMomentNeverShareThePseudo() throws Exception {
        for (int member = 0; member < MEMBERS; member += 2) insert("Reader" + member, "reader" + member);

        List<Integer> answers = atOnce(member -> member % 2 == 0 ? rename("reader" + member, "Shared")
                : register("Shared", "newcomer" + member).getStatus());

        assertThat(answers).filteredOn(status -> status == 409).hasSize(MEMBERS - 1);
        assertThat(pseudos()).containsOnlyOnce("Shared");
    }

    /** Every deployment plays the migration again, over what an older API may have stored since. */
    @Test
    void theMigrationLeavesThePseudoToTheOldestAccountAndCanBeReplayed() throws Exception {
        jdbc.sql("DROP INDEX users_pseudo_lower_key").update();
        insert("Nora", "first");
        insert("NORA ", "second");
        insert("nora-2", "third");

        for (int play = 0; play < 2; play++) scripts.execute(Files.readString(MIGRATION));

        assertThat(pseudos()).containsExactly("Nora", "NORA-3", "nora-2");
        assertThat(register("nora", "fourth").getStatus()).isEqualTo(409);
    }

    /** The API still runs while a deployment plays the migration: neither may end the other in a deadlock. */
    @Test
    void theMigrationWaitsForAProfileEditUnderWay() throws Exception {
        insert("Nora", "first");
        String migration = Files.readString(MIGRATION);

        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<?> replay = Objects.requireNonNull(transactions.<Future<?>>execute(edit -> {
                pseudos();
                var pending = worker.submit(() -> scripts.execute(migration));
                awaitReplay(pending);
                jdbc.sql("UPDATE users SET bio = 'Edited' WHERE email = ?").param(email("first")).update();

                return pending;
            }));

            replay.get(15, TimeUnit.SECONDS);
        }

        assertThat(jdbc.sql("SELECT bio FROM users WHERE email = ?").param(email("first")).query(String.class).single())
                .isEqualTo("Edited");
    }

    /** Wait until the replay is blocked by this edit, which only reads the members so far. */
    private void awaitReplay(Future<?> pending) {
        long start = System.nanoTime();

        while (!pending.isDone() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10)) {
            if (jdbc.sql("""
                    SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted
                        AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                    """).query(Boolean.class).single()) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }

        throw new AssertionError("The migration did not wait for the edit");
    }

    private interface Gesture<T> {
        T by(int member) throws Exception;
    }

    private static <T> List<T> atOnce(Gesture<T> gesture) throws Exception {
        var start = new CyclicBarrier(MEMBERS);

        try (var workers = Executors.newFixedThreadPool(MEMBERS)) {
            var pending = new ArrayList<Callable<T>>();

            for (int i = 0; i < MEMBERS; i++) {
                int member = i;
                pending.add(() -> {
                    start.await(10, TimeUnit.SECONDS);

                    return gesture.by(member);
                });
            }

            var answers = new ArrayList<T>();

            for (Future<T> answer : workers.invokeAll(pending)) answers.add(answer.get());

            return answers;
        }
    }

    private int rename(String name, String pseudo) throws Exception {
        return mvc.perform(patch("/api/users/me").with(user(email(name))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pseudo\":\"" + pseudo + "\"}")).andReturn().getResponse().getStatus();
    }

    private MockHttpServletResponse register(String pseudo, String name) throws Exception {
        String json = JsonMapper.shared().writeValueAsString(
                Map.of("pseudo", pseudo, "email", email(name), "password", "a-long-password"));

        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
    }

    private void insert(String pseudo, String name) {
        jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now())")
                .params(pseudo, email(name)).update();
    }

    private List<@Nullable String> pseudos() {
        return jdbc.sql("SELECT pseudo FROM users WHERE email LIKE '%@pseudo.test' ORDER BY id").query(String.class).list();
    }

    private static String email(String name) {
        return name + "@pseudo.test";
    }
}
