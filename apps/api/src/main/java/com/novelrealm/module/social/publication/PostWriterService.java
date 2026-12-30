package com.novelrealm.module.social.publication;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.publication.CreateSocialPostRequest.PostMediaRequest;

@Service
class PostWriterService {

    private final JdbcClient jdbc;
    private final PostDraftService drafts;
    private final CommunityPolicyService limits;
    private final PostAudienceService audience;

    PostWriterService(JdbcClient jdbc, PostDraftService drafts, CommunityPolicyService limits, PostAudienceService audience) {
        this.jdbc = jdbc;
        this.drafts = drafts;
        this.limits = limits;
        this.audience = audience;
    }

    long publish(long author, CreateSocialPostRequest request) {
        limits.record(author, CommunityPolicyService.Action.POST);
        var gif = request.gif();
        var content = request.content();
        var draft = drafts.draft(author, request, gif != null);
        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id, print_id, review_id, body, is_spoiler,
                    gif_url, gif_preview_url, gif_id, gif_width, gif_height)
                VALUES (:author, :kind, :novel, :chapter, :quote, :print, :review, :body, :spoiler,
                    :url, :preview, :provider, :width, :height) RETURNING id
                """).param("author", author).param("kind", draft.kind().name()).param("novel", draft.novel())
                .param("chapter", draft.chapter()).param("quote", request.quoteId()).param("review", request.reviewId())
                .param("print", request.printId()).param("body", content.words()).param("spoiler", Boolean.TRUE.equals(request.spoiler()))
                .param("url", gif == null ? null : gif.url()).param("preview", gif == null ? null : gif.previewUrl())
                .param("provider", gif == null ? null : gif.providerId()).param("width", gif == null ? null : gif.width())
                .param("height", gif == null ? null : gif.height()).query(Long.class).single();

        attach(author, post, request.images());
        audience.publish(post, author, content);

        return post;
    }

    void edit(long author, long post, UpdateSocialPostRequest request) {
        var draft = drafts.edit(author, post, request);
        limits.requireNotSuspended(author);
        var mentions = audience.revise(post, author, request);
        int changed = jdbc.sql("""
                UPDATE social_post SET body = :body, novel_id = :novel, chapter_id = :chapter,
                    is_spoiler = coalesce(:spoiler, is_spoiler), updated_at = clock_timestamp()
                WHERE id = :post AND (:mentioned OR (body, novel_id, chapter_id, is_spoiler)
                    IS DISTINCT FROM (:body, :novel, :chapter, coalesce(:spoiler, is_spoiler)))
                """).param("body", request.words()).param("novel", draft.novel()).param("chapter", draft.chapter())
                .param("spoiler", request.spoiler()).param("post", post).param("mentioned", mentions.changed()).update();

        if (changed > 0) {
            limits.record(author, CommunityPolicyService.Action.POST);
            audience.edited(post);
        }
    }

    void delete(long author, long post) {
        boolean live = jdbc.sql("SELECT id FROM social_post WHERE id = ? AND author_id = ? AND deleted_at IS NULL FOR UPDATE")
                .params(post, author).query(Long.class).optional().isPresent();

        if (!live) {
            return;
        }

        audience.withdraw(post);
        jdbc.sql("SELECT social_withdraw_post(?, false)").param(post).query().listOfRows();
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
}
