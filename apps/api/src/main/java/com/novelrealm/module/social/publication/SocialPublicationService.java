package com.novelrealm.module.social.publication;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.module.social.feed.SocialPostKind;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.module.social.publication.CreateSocialPostRequest.PostMediaRequest;
import com.novelrealm.platform.web.ApiException;

@Service
@Transactional
class SocialPublicationService {

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final SocialFeedService feed;
    private final CommunityPolicyService limits;
    private final ApplicationEventPublisher events;

    SocialPublicationService(JdbcClient jdbc, SocialAccessService access, SocialFeedService feed,
            CommunityPolicyService limits, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.access = access;
        this.feed = feed;
        this.limits = limits;
        this.events = events;
    }

    /** A replay of the same key answers the same post, so that a retry after a lost answer never posts twice. */
    SocialPostResponse publish(String email, String key, CreateSocialPostRequest request) {
        if (key.isBlank() || key.length() > 128) {
            throw SocialAccessService.invalid(SocialErrorKind.INVALID_IDEMPOTENCY_KEY);
        }

        long author = access.viewer(email);
        access.lockMembers(author, author);
        String fingerprint = fingerprint(request);
        var receipt = jdbc.sql("SELECT fingerprint, post_id FROM social_post_receipt WHERE author_id = ? AND request_key = ?")
                .params(author, key).query(Receipt.class).optional();

        if (receipt.isPresent()) {
            return feed.post(author, receipt.get().replay(fingerprint), false);
        }

        limits.record(author, CommunityPolicyService.Action.POST);
        Draft draft = draft(author, request);
        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id, review_id, body, is_spoiler)
                VALUES (:author, :kind, :novel, :chapter, :quote, :review, :body, :spoiler) RETURNING id
                """).param("author", author).param("kind", draft.kind().name()).param("novel", draft.novel())
                .param("chapter", draft.chapter()).param("quote", request.quoteId()).param("review", request.reviewId())
                .param("body", request.words()).param("spoiler", request.declaredSpoiler()).query(Long.class).single();

        attach(author, post, request.images());
        jdbc.sql("INSERT INTO social_post_receipt(author_id, request_key, fingerprint, post_id) VALUES (?, ?, ?, ?)")
                .params(author, key, fingerprint, post).update();

        return feed.post(author, post, false);
    }

    void delete(String email, long post) {
        long author = access.viewer(email);
        access.lockMembers(author, author);
        boolean live = jdbc.sql("SELECT id FROM social_post WHERE id = ? AND author_id = ? AND deleted_at IS NULL FOR UPDATE")
                .params(post, author).query(Long.class).optional().isPresent();

        if (!live) {
            return;
        }

        events.publishEvent(new PostActivityEvent.PostWithdrawn(author, post));
        jdbc.sql("SELECT social_withdraw_post(?, false)").param(post).query().listOfRows();
    }

    private Draft draft(long author, CreateSocialPostRequest request) {
        int attachments = (request.quoteId() == null ? 0 : 1) + (request.reviewId() == null ? 0 : 1)
                + (request.images().isEmpty() ? 0 : 1);

        if (attachments > 1) {
            throw SocialAccessService.invalid(SocialErrorKind.POST_SINGLE_ATTACHMENT);
        }

        Long quoteId = request.quoteId();

        if (quoteId != null) {
            return quote(author, quoteId, request);
        }

        Long reviewId = request.reviewId();

        return reviewId != null ? review(author, reviewId, request) : note(author, request);
    }

    /** A card always shows its book: the post hangs on the quote's chapter, whatever the request names. */
    private Draft quote(long author, long quoteId, CreateSocialPostRequest request) {
        Draft draft = jdbc.sql("""
                SELECT 'QUOTE' AS kind, c.novel_id AS novel, q.chapter_id AS chapter
                FROM passage_annotation q JOIN chapters c ON c.id = q.chapter_id
                WHERE q.id = ? AND q.user_id = ? AND q.kind = 'QUOTE' FOR KEY SHARE OF q, c
                """).params(quoteId, author).query(Draft.class).optional().orElseThrow(SocialAccessService::unavailable);

        requireSame(request.novelId(), draft.novel(), SocialErrorKind.QUOTE_NOVEL_MISMATCH);
        requireSame(request.chapterId(), draft.chapter(), SocialErrorKind.QUOTE_CHAPTER_MISMATCH);
        requireUnpublished("quote_id", quoteId, SocialErrorKind.QUOTE_ALREADY_POSTED);

        return draft;
    }

    private Draft review(long author, long reviewId, CreateSocialPostRequest request) {
        long novel = jdbc.sql("SELECT novel_id FROM review WHERE id = ? AND user_id = ? FOR SHARE")
                .params(reviewId, author).query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        requireSame(request.novelId(), novel, SocialErrorKind.REVIEW_NOVEL_MISMATCH);
        requireUnpublished("review_id", reviewId, SocialErrorKind.REVIEW_ALREADY_POSTED);

        return new Draft(SocialPostKind.REVIEW, novel, chapter(novel, request.chapterId()));
    }

    /** A free post needs words or an image, and may name a novel, or a chapter, which names its novel. */
    private Draft note(long author, CreateSocialPostRequest request) {
        if (request.words() == null && request.images().isEmpty()) {
            throw SocialAccessService.invalid(SocialErrorKind.POST_EMPTY);
        }

        Long novel = request.novelId();

        if (request.chapterId() != null) {
            long owner = jdbc.sql("SELECT novel_id FROM chapters WHERE id = ? FOR KEY SHARE").param(request.chapterId())
                    .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
            requireSame(novel, owner, SocialErrorKind.POST_CHAPTER_NOVEL_MISMATCH);
            novel = owner;
        } else if (novel != null) {
            boolean exists = jdbc.sql("SELECT id FROM novels WHERE id = ? FOR KEY SHARE").param(novel)
                    .query(Long.class).optional().isPresent();

            if (!exists) {
                throw SocialAccessService.unavailable();
            }
        }

        return new Draft(SocialPostKind.NOTE, novel, request.chapterId());
    }

    private void attach(long author, long post, List<PostMediaRequest> media) {
        for (int position = 0; position < media.size(); position++) {
            var image = media.get(position);
            String alt = image.alt() == null || image.alt().isBlank() ? null : image.alt().strip();
            int bound = jdbc.sql("""
                    UPDATE social_media SET post_id = ?, position = ?, alt = ? WHERE id = ? AND owner_id = ? AND post_id IS NULL
                    """).param(post).param(position).param(alt).param(image.id()).param(author).update();

            if (bound != 1) {
                throw SocialAccessService.invalid(SocialErrorKind.IMAGE_EXPIRED);
            }
        }
    }

    private @Nullable Long chapter(long novel, @Nullable Long chapter) {
        if (chapter == null) {
            return null;
        }

        return jdbc.sql("SELECT id FROM chapters WHERE id = ? AND novel_id = ? FOR KEY SHARE")
                .params(chapter, novel).query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
    }

    private void requireUnpublished(String column, @Nullable Long source, SocialErrorKind code) {
        boolean published = jdbc.sql("SELECT EXISTS (SELECT 1 FROM social_post WHERE " + column + " = ?)").param(source)
                .query(Boolean.class).single();

        if (published) {
            throw SocialAccessService.conflict(code);
        }
    }

    private static void requireSame(@Nullable Long requested, @Nullable Long actual, SocialErrorKind code) {
        if (requested != null && !Objects.equals(requested, actual)) {
            throw SocialAccessService.invalid(code);
        }
    }

    private static String fingerprint(CreateSocialPostRequest request) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JsonMapper.shared().writeValueAsBytes(request)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record Draft(SocialPostKind kind, @Nullable Long novel, @Nullable Long chapter) {}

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
