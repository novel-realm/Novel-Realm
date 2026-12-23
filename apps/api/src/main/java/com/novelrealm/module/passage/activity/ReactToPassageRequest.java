package com.novelrealm.module.passage.activity;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.passage.annotation.AnchorRequest;

/**
 * Puts or removes an emoji on a block. The hashes of the block and of its neighbours are optional: without them the
 * server computes them from the text.
 *
 * @param active whether the reader wants the emoji on the block, so that the same call twice changes nothing; without
 *     it, as an older app sends, an emoji the reader already put is removed and another one is added
 */
record ReactToPassageRequest(
        @NotNull(message = "{BLOCK_REQUIRED}")
        @Min(value = 0, message = "{BLOCK_INDEX_INVALID}")
        Integer blockIndex,

        @NotBlank(message = "{EMOJI_REQUIRED}")
        String emoji,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String textHash,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String prevHash,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String nextHash,

        @Nullable Boolean active
) {
    AnchorRequest anchor() {
        return new AnchorRequest(blockIndex, textHash, prevHash, nextHash);
    }
}
