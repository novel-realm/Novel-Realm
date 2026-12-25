package com.novelrealm.module.account.directory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.CommunityPolicyService.Action;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@SpringBootTest(properties = {"app.community.limits.reaction=3", "app.community.terms-version=2"})
@Import(PostgresContainerConfiguration.class)
class CommunityPolicyServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private CommunityPolicyService policy;
    private long reader;

    @BeforeEach
    void prepare() {
        reader = jdbc.sql("""
                INSERT INTO users(pseudo, email, created_at, updated_at)
                VALUES ('PolicyReader', 'policy@example.test', now(), now()) RETURNING id
                """).query(Long.class).single();
    }

    @AfterEach
    void remove() {
        jdbc.sql("DELETE FROM users WHERE id = ?").param(reader).update();
    }

    @Test
    void anEarlierVersionKeepsReadingAndReportingAvailableUntilTheNextContribution() {
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(reader).update();
        transactions.executeWithoutResult(status -> policy.record(reader, Action.REPORT));
        assertThat(policy.termsAccepted(reader)).isFalse();

        for (Action action : Action.values()) {
            if (action.terms) {
                assertThatThrownBy(() -> transactions.executeWithoutResult(status -> policy.record(reader, action)))
                        .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code().name()).isEqualTo("COMMUNITY_TERMS_REQUIRED"));
            }
        }

        policy.accept(reader);
        assertThat(policy.termsAccepted(reader)).isTrue();
        transactions.executeWithoutResult(status -> policy.record(reader, Action.COMMENT));
    }

    @Test
    void aSuspensionRefusesEveryActionButAReportUntilItIsLifted() {
        policy.accept(reader);
        jdbc.sql("INSERT INTO member_suspension(user_id, reason_code) VALUES (?, 'SPAM')").param(reader).update();

        for (Action action : Action.values()) {
            if (action == Action.REPORT) {
                transactions.executeWithoutResult(status -> policy.record(reader, action));
            } else {
                assertThatThrownBy(() -> transactions.executeWithoutResult(status -> policy.record(reader, action)))
                        .isInstanceOfSatisfying(ApiException.class,
                                error -> assertThat(error.code()).isEqualTo(AccountErrorKind.ACCOUNT_SUSPENDED));
            }
        }

        transactions.executeWithoutResult(status -> policy.recordWithdrawal(reader, Action.REACTION));
        jdbc.sql("UPDATE member_suspension SET lifted_at = now() WHERE user_id = ?").param(reader).update();
        transactions.executeWithoutResult(status -> policy.record(reader, Action.COMMENT));
    }

    @Test
    void concurrentRequestsShareTheWindowAndAbortedWritesAreFree() throws Exception {
        transactions.executeWithoutResult(status -> {
            policy.record(reader, Action.REACTION);
            status.setRollbackOnly();
        });

        try (var workers = Executors.newFixedThreadPool(8)) {
            var results = new ArrayList<Future<Boolean>>();

            for (int i = 0; i < 16; i++) results.add(workers.submit(this::react));

            int successes = 0;

            for (var result : results) {
                if (result.get()) successes++;
            }

            assertThat(successes).isEqualTo(3);
        }

        jdbc.sql("UPDATE community_usage SET resets_at = now() WHERE user_id = ?").param(reader).update();
        assertThat(react()).isTrue();
    }

    private boolean react() {
        try {
            transactions.executeWithoutResult(status -> policy.record(reader, Action.REACTION));

            return true;
        } catch (ApiException error) {
            assertThat(error.code()).isEqualTo(Platform.TOO_MANY_REQUESTS);
            assertThat(error.getHeaders().getFirst("Retry-After")).matches("[1-9][0-9]*");

            return false;
        }
    }
}
