package com.novelrealm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
public class PostgresFunctionCallsGateTest {

    @Test
    void aSecondMeasurementOnTheSameConnectionExcludesEarlierCalls(@Autowired JdbcClient jdbc) {
        var all = new FunctionCalls(jdbc, "social_hidden");
        jdbc.sql("SELECT social_hidden(1, n) FROM generate_series(1, 10) n").query(Boolean.class).list();

        var latest = new FunctionCalls(jdbc, "social_hidden");
        jdbc.sql("SELECT social_hidden(1, 2)").query(Boolean.class).single();

        assertThat(all.count()).isEqualTo(11);
        assertThat(latest.count()).isOne();
    }

    // A pooled connection can retain unflushed counters even after a rollback.
    public static final class FunctionCalls {
        private final JdbcClient jdbc;
        private final String function;
        private final long before;

        public FunctionCalls(JdbcClient jdbc, String function) {
            this.jdbc = jdbc;
            this.function = function;
            jdbc.sql("SET LOCAL track_functions = 'all'").update();
            before = total();
        }

        public long count() {
            return total() - before;
        }

        private long total() {
            return jdbc.sql("SELECT coalesce(sum(calls), 0) FROM pg_stat_xact_user_functions WHERE funcname = ?")
                    .param(function).query(Long.class).single();
        }
    }
}
