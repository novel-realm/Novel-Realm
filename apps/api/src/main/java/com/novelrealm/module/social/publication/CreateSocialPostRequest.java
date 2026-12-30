package com.novelrealm.module.social.publication;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;

/**
 * A post: the author's words, at most one attachment (a quote, a review, a GIF, or one to four uploaded images) and an optional
 * book, a novel or one of its chapters. The server derives the kind from the attachment. {@code spoiler} declares the
 * post a spoiler, veiled for every other member until they reveal it; left out, it is not one. Left out, it stays out of
 * the fingerprint too, so that a retry sent before the field existed still matches its receipt.
 */
public record CreateSocialPostRequest(
        @Nullable @Size(max = 1000, message = "{POST_TOO_LONG}") String text,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long novelId,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long chapterId,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long quoteId,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long reviewId,
        @Nullable @Size(max = 4, message = "{TOO_MANY_IMAGES}")
        List<@NotNull(message = "{SOCIAL_ID_REQUIRED}") @Valid PostMediaRequest> media,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean spoiler,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable List<Long> mentionedUserIds,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Size(max = 500, message = "{COMMENT_GIF_URL_TOO_LONG}") String gifUrl,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Size(max = 500, message = "{COMMENT_GIF_URL_TOO_LONG}") String gifPreviewUrl,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Size(max = 100, message = "{GIF_ID_TOO_LONG}") String gifId,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @PositiveOrZero(message = "{GIF_SIZE_INVALID}") Integer gifWidth,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @PositiveOrZero(message = "{GIF_SIZE_INVALID}") Integer gifHeight,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long printId) {

    @Nullable GifAttachment gif() {
        return GifAttachment.attached(gifUrl, gifPreviewUrl)
                .map(attached -> attached.describedAs(gifId, gifWidth, gifHeight)).orElse(null);
    }

    /** An uploaded image, and the description a screen reader reads in its place. */
    public record PostMediaRequest(@Positive(message = "{SOCIAL_ID_INVALID}") long id,
            @Nullable @Size(max = 500, message = "{ALT_TOO_LONG}") String alt) {}

    List<PostMediaRequest> images() {
        return media == null ? List.of() : media;
    }

    UpdateSocialPostRequest content() {
        return new UpdateSocialPostRequest(text, novelId, chapterId, spoiler, mentionedUserIds);
    }
}
