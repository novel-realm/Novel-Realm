package com.novelrealm.module.social.publication;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.platform.web.ApiException;

@Service
@Transactional
class SocialPublicationService {

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final SocialFeedService feed;
    private final PostWriterService writer;

    SocialPublicationService(JdbcClient jdbc, SocialAccessService access, SocialFeedService feed, PostWriterService writer) {
        this.jdbc = jdbc;
        this.access = access;
        this.feed = feed;
        this.writer = writer;
    }

    /** A replay of the same key answers the same post, so that a retry after a lost answer never posts twice. */
    SocialPostResponse publish(String email, String key, CreateSocialPostRequest request) {
        if (key.isBlank() || key.length() > 128) {
            throw SocialAccessService.invalid(SocialErrorKind.INVALID_IDEMPOTENCY_KEY);
        }

        long author = lockAuthor(email);
        String fingerprint = fingerprint(request);
        var receipt = jdbc.sql("SELECT fingerprint, post_id FROM social_post_receipt WHERE author_id = ? AND request_key = ?")
                .params(author, key).query(Receipt.class).optional();

        if (receipt.isPresent()) {
            return feed.post(author, receipt.get().replay(fingerprint), false);
        }

        long post = writer.publish(author, request);
        jdbc.sql("INSERT INTO social_post_receipt(author_id, request_key, fingerprint, post_id) VALUES (?, ?, ?, ?)")
                .params(author, key, fingerprint, post).update();

        return feed.post(author, post, false);
    }

    SocialPostResponse edit(String email, long post, UpdateSocialPostRequest request) {
        long author = lockAuthor(email);
        writer.edit(author, post, request);

        return feed.post(author, post, false);
    }

    void delete(String email, long post) {
        writer.delete(lockAuthor(email), post);
    }

    private long lockAuthor(String email) {
        long author = access.viewer(email);
        access.lockMembers(author, author);

        return author;
    }

    private static String fingerprint(CreateSocialPostRequest request) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JsonMapper.shared().writeValueAsBytes(request)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record Receipt(String fingerprint, @Nullable Long postId) {

        long replay(String candidate) {
            if (!fingerprint.equals(candidate)) {
                throw new ApiException(SocialErrorKind.POST_KEY_REUSED);
            }

            if (postId == null) {
                throw new ApiException(SocialErrorKind.POST_REMOVED);
            }

            return postId;
        }
    }
}
