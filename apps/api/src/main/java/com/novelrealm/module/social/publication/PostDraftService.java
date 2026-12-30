package com.novelrealm.module.social.publication;

import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.passage.quotecard.print.PrintedPassageService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialPostKind;

@Service
class PostDraftService {

    private final JdbcClient jdbc;

    private final PrintedPassageService prints;

    PostDraftService(JdbcClient jdbc, PrintedPassageService prints) {
        this.prints = prints;
        this.jdbc = jdbc;
    }

    Draft draft(long author, CreateSocialPostRequest request, boolean gif) {
        int attachments = (request.quoteId() == null ? 0 : 1) + (request.reviewId() == null ? 0 : 1)
                + (request.images().isEmpty() ? 0 : 1) + (gif ? 1 : 0);

        if (attachments > 1 || (request.printId() != null && request.quoteId() == null)) {
            throw SocialAccessService.invalid(SocialErrorKind.POST_SINGLE_ATTACHMENT);
        }

        var content = request.content();
        Long quoteId = request.quoteId();

        if (quoteId != null) {
            prints.requirePrint(author, quoteId, request.printId());

            return quote(author, quoteId, content);
        }

        Long reviewId = request.reviewId();

        return reviewId != null ? review(author, reviewId, content) : note(content, attachments > 0);
    }

    /** A card always shows its book: the post hangs on the quote's chapter, whatever the request names. */
    private Draft quote(long author, long quoteId, UpdateSocialPostRequest request) {
        Draft draft = jdbc.sql("""
                SELECT 'QUOTE' AS kind, c.novel_id AS novel, q.chapter_id AS chapter
                FROM passage_annotation q JOIN chapters c ON c.id = q.chapter_id
                WHERE q.id = ? AND q.user_id = ? AND q.kind = 'QUOTE' FOR KEY SHARE OF q, c
                """).params(quoteId, author).query(Draft.class).optional().orElseThrow(SocialAccessService::unavailable);

        Draft checked = anchored(draft, request);
        requireUnpublished("quote_id", quoteId, SocialErrorKind.QUOTE_ALREADY_POSTED);

        return checked;
    }

    private Draft review(long author, long reviewId, UpdateSocialPostRequest request) {
        long novel = jdbc.sql("SELECT novel_id FROM review WHERE id = ? AND user_id = ? FOR SHARE")
                .params(reviewId, author).query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        Draft checked = anchored(new Draft(SocialPostKind.REVIEW, novel, null), request);
        requireUnpublished("review_id", reviewId, SocialErrorKind.REVIEW_ALREADY_POSTED);

        return checked;
    }

    Draft edit(long author, long post, UpdateSocialPostRequest request) {
        var current = jdbc.sql("""
                SELECT p.kind, p.novel_id, p.chapter_id, p.moderator_anchored,
                    p.gif_url IS NOT NULL OR EXISTS (SELECT FROM social_media WHERE post_id = p.id) AS illustrated
                FROM social_post p WHERE p.id = ? AND p.author_id = ? AND p.deleted_at IS NULL AND p.hidden_at IS NULL
                FOR UPDATE OF p
                """).params(post, author).query(Original.class).optional().orElseThrow(SocialAccessService::unavailable);
        var source = new Draft(current.kind(), current.novelId(), current.chapterId());

        if (current.moderatorAnchored()) {
            requireSame(request.novelId(), source.novel(), SocialErrorKind.CHAPTER_NOT_IN_POST_NOVEL);
            requireSame(request.chapterId(), source.chapter(), SocialErrorKind.CHAPTER_NOT_IN_POST_NOVEL);

            if (source.kind() == SocialPostKind.NOTE) requireContent(request, current.illustrated());

            return source;
        }

        return source.kind() == SocialPostKind.NOTE ? note(request, current.illustrated()) : anchored(source, request);
    }

    private Draft anchored(Draft source, UpdateSocialPostRequest request) {
        if (source.kind() == SocialPostKind.QUOTE) {
            requireSame(request.novelId(), source.novel(), SocialErrorKind.QUOTE_NOVEL_MISMATCH);
            requireSame(request.chapterId(), source.chapter(), SocialErrorKind.QUOTE_CHAPTER_MISMATCH);

            return source;
        }

        long novel = Objects.requireNonNull(source.novel());
        requireSame(request.novelId(), novel, SocialErrorKind.REVIEW_NOVEL_MISMATCH);

        return new Draft(SocialPostKind.REVIEW, novel, chapter(novel, request.chapterId()));
    }

    private static void requireContent(UpdateSocialPostRequest request, boolean attached) {
        if (request.words() == null && !attached) {
            throw SocialAccessService.invalid(SocialErrorKind.POST_EMPTY);
        }
    }

    private Draft note(UpdateSocialPostRequest request, boolean attached) {
        requireContent(request, attached);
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

    private record Original(SocialPostKind kind, @Nullable Long novelId, @Nullable Long chapterId,
            boolean moderatorAnchored, boolean illustrated) {}

    record Draft(SocialPostKind kind, @Nullable Long novel, @Nullable Long chapter) {}
}
