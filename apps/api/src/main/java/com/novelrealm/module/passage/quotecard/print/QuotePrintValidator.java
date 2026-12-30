package com.novelrealm.module.passage.quotecard.print;

import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.STORY_HEIGHT;
import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.WIDTH;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest;
import com.novelrealm.platform.web.ApiException;

final class QuotePrintValidator {

    private static final int MAX_RECIPE_BYTES = 12 * 1024;
    private static final int PORTRAIT_HEIGHT = 1350;

    private QuotePrintValidator() {}

    static void size(long bytes) {
        if (bytes > MAX_RECIPE_BYTES) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_INVALID_CARD);
        }
    }

    static String recipe(CardRecipeRequest recipe, String original) {
        var words = recipe.words();
        String text = words.rewrite() == null ? original : words.rewrite();

        if (words.kept() != null) {
            range(text, words.kept().start(), words.kept().end());
        }

        words.marks().forEach(mark -> range(text, mark.start(), mark.end()));
        String json = JsonMapper.shared().writeValueAsString(recipe);
        size(json.getBytes(StandardCharsets.UTF_8).length);

        return json;
    }

    private static void range(String text, int start, int end) {
        if (start >= end || end > text.length() || Character.isLowSurrogate(text.charAt(start))
                || Character.isHighSurrogate(text.charAt(end - 1))) {
            throw new ApiException(PassageErrorKind.QUOTE_CARD_INVALID_PASSAGE);
        }
    }

    static void dimensions(int width, int height) {
        if (width != WIDTH || (height != WIDTH && height != PORTRAIT_HEIGHT && height != STORY_HEIGHT)) {
            throw new ApiException(PassageErrorKind.QUOTE_PRINT_IMAGE);
        }
    }

    static String fingerprint(String recipe, byte[] jpeg) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(recipe.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(digest.digest(jpeg));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
