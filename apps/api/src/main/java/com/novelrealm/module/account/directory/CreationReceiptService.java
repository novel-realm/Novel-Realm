package com.novelrealm.module.account.directory;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/** A reader's submission keys survive removal of the created content but leave with their account. */
@Service
public class CreationReceiptService {

    private static final int MAX_KEY_LENGTH = 128;

    private final JdbcClient jdbc;

    public CreationReceiptService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public enum Operation {
        CHAPTER_COMMENT, PASSAGE_COMMENT, POST_REPLY, POST_COMMENT, QUOTE, CARD_STYLE, CARD_SAVE, CARD_STYLE_EDIT
    }

    /** The target id belongs to the request, so reusing a key in another discussion is a conflict. */
    public record Submission(long author, Operation operation, @Nullable String key, long target, Object request) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean recorded(long author, Operation operation, String key) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM creation_receipt WHERE author_id = ? AND operation = ? AND request_key = ?)
                """).params(author, operation.name(), key).query(Boolean.class).single();
    }

    /**
     * Called with the author's writer lock already held, in the same transaction as the insert. Only the result id
     * is kept, so replay can check current visibility and never restore a withdrawn message or old profile data.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> T once(Submission submission, Supplier<T> create, LongFunction<T> replay, ToLongFunction<T> id) {
        String key = submission.key();

        if (key == null) {
            return create.get();
        }

        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw new ApiException(ErrorKind.Platform.INVALID_PARAMETER, Map.of("name", "Idempotency-Key"));
        }

        String fingerprint = fingerprint(submission);
        var previous = jdbc.sql("""
                SELECT fingerprint, result_id FROM creation_receipt
                WHERE author_id = ? AND operation = ? AND request_key = ?
                """).params(submission.author(), submission.operation().name(), key).query(Receipt.class).optional();

        if (previous.isPresent()) {
            if (!previous.get().fingerprint().equals(fingerprint)) {
                throw new ApiException(ErrorKind.Platform.REQUEST_CONFLICT);
            }

            return replay.apply(previous.get().resultId());
        }

        T result = create.get();
        jdbc.sql("""
                INSERT INTO creation_receipt(author_id, operation, request_key, fingerprint, result_id)
                VALUES (?, ?, ?, ?, ?)
                """).params(submission.author(), submission.operation().name(), key, fingerprint, id.applyAsLong(result)).update();

        return result;
    }

    @EventListener
    @Transactional
    void forget(AccountDeletedEvent event) {
        jdbc.sql("DELETE FROM creation_receipt WHERE author_id = ?").param(event.userId()).update();
    }

    private static String fingerprint(Submission submission) {
        byte[] content = JsonMapper.shared().writeValueAsBytes(List.of(submission.target(), submission.request()));

        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record Receipt(String fingerprint, long resultId) {}
}
