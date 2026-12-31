package com.novelrealm.module.messaging.share;

import java.math.BigDecimal;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.print.QuotePrintResponse;
import com.novelrealm.module.social.feed.SocialPostResponse;

/**
 * A share carries its message and quote marks together so an installed client can veil either one.
 *
 * @param chapterSourceNumber the number the source gives the chapter, which a veiled share shows too
 */
public record MessageShareResponse(long novelId, String novelTitle, @Nullable String coverUrl, @Nullable Long chapterId,
        @Nullable Integer chapterNumber, @Nullable Long quoteId, @Nullable Integer blockIndex, @Nullable String quoteText,
        boolean spoilerHidden, boolean spoiler, @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String novelAuthor,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String chapterTitle,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(defaultValue = "false") @Nullable Boolean chapterUnnumbered,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable BigDecimal chapterSourceNumber,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuoteCardResponse card,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuotePrintResponse print,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Long quotePostId,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable DirectMemberResponse quoteAuthor) {

    /** Only the frozen card of the post that this viewer may read. Its caption and mentions stay in the feed. */
    static MessageShareResponse published(SocialPostResponse post, boolean preview, boolean messageMarked) {
        var book = Objects.requireNonNull(post.book());
        boolean marked = messageMarked || (post.spoiler() && !post.mine());
        boolean hidden = post.spoilerHidden() || (preview && marked);
        var content = hidden ? null : post.content();
        var writer = post.author();
        var author = post.mine() ? null : new DirectMemberResponse(writer.id(), writer.pseudo(), writer.avatarUrl(), writer.deleted());

        return new MessageShareResponse(book.novelId(), book.title(), book.coverImageUrl(),
                hidden ? null : book.chapterId(), book.chapterNumber(), content == null ? null : content.quoteId(),
                null, content == null ? null : content.quotedText(), hidden, marked, book.novelRef(),
                hidden ? null : book.chapterRef(), book.author(), hidden ? null : book.chapterTitle(),
                book.chapterUnnumbered(), book.chapterSourceNumber(), content == null ? null : content.card(),
                content == null ? null : content.print(), post.id(), author);
    }
}
