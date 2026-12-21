package com.novelrealm.module.account.directory;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** A single row per member and action. The database clock and row lock are shared across API instances. */
@Service
public class CommunityPolicyService {

    public enum Action {
        COMMENT(120, true), POST(60, true), IMAGE(500, true, 86400), MESSAGE(300, true),
        REQUEST(100, false, 86400), REACTION(600, false), FOLLOW(240, false), REPORT(120, false),
        REVIEW(60, true), PROFILE(60, true);

        final int initial;
        final boolean terms;
        final int seconds;

        Action(int initial, boolean terms) {
            this(initial, terms, 60);
        }

        Action(int initial, boolean terms, int seconds) {
            this.initial = initial;
            this.terms = terms;
            this.seconds = seconds;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(CommunityPolicyService.class);

    private final JdbcClient jdbc;
    private final int version;
    private final Map<Action, Integer> limits = new EnumMap<>(Action.class);
    private final Map<Action, LongAdder> rejected = new EnumMap<>(Action.class);

    CommunityPolicyService(JdbcClient jdbc, Environment environment) {
        this.jdbc = jdbc;
        version = environment.getProperty("app.community.terms-version", Integer.class, 1);

        for (Action action : Action.values()) {
            String key = "app.community.limits." + action.name().toLowerCase(Locale.ROOT);
            int limit = environment.getProperty(key, Integer.class, action.initial);

            if (limit < 1 || version < 1) throw new IllegalArgumentException("Invalid community policy");

            limits.put(action, limit);
            rejected.put(action, new LongAdder());
        }
    }

    public boolean termsAccepted(long member) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM social_preference WHERE user_id = ? AND terms_accepted_at IS NOT NULL AND terms_version >= ?)
                """).params(member, version).query(Boolean.class).single();
    }

    public void accept(long member) {
        jdbc.sql("""
                INSERT INTO social_preference(user_id, terms_accepted_at, terms_version) VALUES (?, now(), ?)
                ON CONFLICT (user_id) DO UPDATE SET terms_accepted_at = now(), terms_version = excluded.terms_version
                WHERE social_preference.terms_accepted_at IS NULL OR social_preference.terms_version < excluded.terms_version
                """).params(member, version).update();
    }

    public boolean imagesAllowed(long member) {
        return jdbc.sql("""
                SELECT NOT EXISTS (SELECT FROM community_usage WHERE user_id = ? AND action = 'IMAGE'
                    AND resets_at > clock_timestamp() AND used >= ?)
                """).params(member, limits.getOrDefault(Action.IMAGE, Action.IMAGE.initial)).query(Boolean.class).single();
    }

    /** Call after identifying a replay. Rollback refunds the reservation if the write fails. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long member, Action action) {
        if (action.terms && !termsAccepted(member)) {
            throw new ApiException(AccountErrorKind.COMMUNITY_TERMS_REQUIRED);
        }

        var usage = jdbc.sql("""
                INSERT INTO community_usage AS u(user_id, action, resets_at, used)
                VALUES (?, ?, clock_timestamp() + make_interval(secs => ?), 1)
                ON CONFLICT (user_id, action) DO UPDATE SET
                    resets_at = CASE WHEN u.resets_at <= statement_timestamp() THEN excluded.resets_at ELSE u.resets_at END,
                    used = CASE WHEN u.resets_at <= statement_timestamp() THEN 1 ELSE u.used + 1 END
                RETURNING used, greatest(1, ceil(extract(epoch FROM resets_at - clock_timestamp())))::int AS seconds
                """).params(member, action.name(), action.seconds).query(Usage.class).single();

        if (usage.used() > limits.getOrDefault(action, action.initial)) {
            java.util.Objects.requireNonNull(rejected.get(action)).increment();
            var error = new ApiException(Platform.TOO_MANY_REQUESTS);
            error.getHeaders().set(HttpHeaders.RETRY_AFTER, Integer.toString(usage.seconds()));

            throw error;
        }
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.MINUTES)
    void logRejections() {
        rejected.forEach((action, counter) -> {
            long count = counter.sumThenReset();

            if (count > 0) log.info("Community limit {} rejected {} requests in the last minute", action, count);
        });
    }

    private record Usage(int used, int seconds) {}
}
