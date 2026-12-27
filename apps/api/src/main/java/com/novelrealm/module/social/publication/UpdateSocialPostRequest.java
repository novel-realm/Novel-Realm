package com.novelrealm.module.social.publication;

import java.util.List;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.platform.web.SafeTextValidator;

/** The complete caption and book selection. Omission of the spoiler switch keeps its previous value. */
record UpdateSocialPostRequest(
        @Nullable @Size(max = 1000, message = "{POST_TOO_LONG}") String text,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long novelId,
        @Nullable @Positive(message = "{SOCIAL_ID_INVALID}") Long chapterId,
        @Nullable Boolean spoiler,
        @Nullable List<Long> mentionedUserIds) {

    @Nullable String words() {
        return SafeTextValidator.words(text);
    }
}
