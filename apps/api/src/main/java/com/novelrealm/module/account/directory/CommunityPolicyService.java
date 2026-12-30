package com.novelrealm.module.account.directory;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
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
@EnableConfigurationProperties(CommunityProperties.class)
public class CommunityPolicyService {

    public enum Action {
        COMMENT(true), POST(true), IMAGE(true, 86400), MESSAGE(true), REQUEST(false, 86400), REACTION(false),
        FOLLOW(false), REPORT(false), REVIEW(true), PROFILE(true);

        final boolean terms;
        final int seconds;

        Action(boolean terms) {
            this(terms, 60);
        }

        Action(boolean terms, int seconds) {
            this.terms = terms;
            this.seconds = seconds;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(CommunityPolicyService.class);

    private final JdbcClient jdbc;
    private final CommunityProperties settings;
    private final Map<Action, LongAdder> rejected = new EnumMap<>(Action.class);

    CommunityPolicyService(JdbcClient jdbc, CommunityProperties settings) {
        this.jdbc = jdbc;
        this.settings = settings;

        for (Action action : Action.values()) rejected.put(action, new LongAdder());
    }

    public boolean termsAccepted(long member) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM social_preference WHERE user_id = ? AND terms_accepted_at IS NOT NULL AND terms_version >= ?)
                """).params(member, settings.termsVersion()).query(Boolean.class).single();
    }

    public void accept(long member) {
        jdbc.sql("""
                INSERT INTO social_preference(user_id, terms_accepted_at, terms_version) VALUES (?, now(), ?)
                ON CONFLICT (user_id) DO UPDATE SET terms_accepted_at = now(), terms_version = excluded.terms_version
                WHERE social_preference.terms_accepted_at IS NULL OR social_preference.terms_version < excluded.terms_version
                """).params(member, settings.termsVersion()).update();
    }

    public boolean imagesAllowed(long member) {
        return jdbc.sql("""
                SELECT NOT EXISTS (SELECT FROM community_usage WHERE user_id = ? AND action = 'IMAGE'
                    AND resets_at > clock_timestamp() AND used >= ?)
                """).params(member, settings.limit(Action.IMAGE)).query(Boolean.class).single();
    }

    /**
     * For the writes others read that {@link #record} does not count. Reading, syncing, and taking back or deleting
     * one's own content stay open to a suspended member.
     *
     * @throws ApiException {@code ACCOUNT_SUSPENDED} while a suspension is in force
     */
    public void requireNotSuspended(long member) {
        if (suspended(member)) {
            throw new ApiException(AccountErrorKind.ACCOUNT_SUSPENDED);
        }
    }

    public boolean suspended(long member) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM member_suspension
                    WHERE user_id = ? AND lifted_at IS NULL AND (ends_at IS NULL OR ends_at > now()))
                """).param(member).query(Boolean.class).single();
    }

    /** Call after identifying a replay. Rollback refunds the reservation if the write fails. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long member, Action action) {
        if (action != Action.REPORT) requireNotSuspended(member);

        if (action.terms && !termsAccepted(member)) {
            throw new ApiException(AccountErrorKind.COMMUNITY_TERMS_REQUIRED);
        }

        count(member, action);
    }

    /** Private cards share the upload budget. Publishing or sending one checks the community terms separately. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCardUpload(long member) {
        requireNotSuspended(member);
        count(member, Action.IMAGE);
    }

    /** Counts a reaction or a follow the member takes back with those they give, whether or not they are suspended. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordWithdrawal(long member, Action action) {
        count(member, action);
    }

    private void count(long member, Action action) {
        var usage = jdbc.sql("""
                INSERT INTO community_usage AS u(user_id, action, resets_at, used)
                VALUES (?, ?, clock_timestamp() + make_interval(secs => ?), 1)
                ON CONFLICT (user_id, action) DO UPDATE SET
                    resets_at = CASE WHEN u.resets_at <= statement_timestamp() THEN excluded.resets_at ELSE u.resets_at END,
                    used = CASE WHEN u.resets_at <= statement_timestamp() THEN 1 ELSE u.used + 1 END
                RETURNING used, greatest(1, ceil(extract(epoch FROM resets_at - clock_timestamp())))::int AS seconds
                """).params(member, action.name(), action.seconds).query(Usage.class).single();

        if (usage.used() > settings.limit(action)) {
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
