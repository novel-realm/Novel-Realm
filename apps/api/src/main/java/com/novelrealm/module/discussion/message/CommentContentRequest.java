package com.novelrealm.module.discussion.message;

import java.util.Optional;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.SafeTextValidator;

public interface CommentContentRequest {

    @Nullable String body();

    @Nullable String gifUrl();

    @Nullable String gifPreviewUrl();

    @Nullable String gifId();

    @Nullable Integer gifWidth();

    @Nullable Integer gifHeight();

    default Content content() {
        Optional<GifAttachment> gif = GifAttachment.attached(gifUrl(), gifPreviewUrl())
                .map(attached -> attached.describedAs(gifId(), gifWidth(), gifHeight()));

        return new Content(text(body(), gif::isPresent), gif);
    }

    static String text(@Nullable String body, BooleanSupplier hasGif) {
        String text = SafeTextValidator.words(body);

        if (text == null && !hasGif.getAsBoolean()) {
            throw new ApiException(DiscussionErrorKind.MESSAGE_EMPTY);
        }

        return text == null ? "" : text;
    }

    record Content(String body, Optional<GifAttachment> gif) {}
}
