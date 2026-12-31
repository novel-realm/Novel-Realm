package com.novelrealm.module.messaging.share;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.composition.MessageContentValidator;
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.anchor.QuoteAnchorService;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.platform.web.ApiException;

@Service
public class MessageShareService {

    private final NovelCatalogService novels;
    private final ChapterLookupService chapters;
    private final QuoteAnchorService quotes;
    private final SocialFeedService feed;

    MessageShareService(NovelCatalogService novels, ChapterLookupService chapters, QuoteAnchorService quotes, SocialFeedService feed) {
        this.novels = novels;
        this.chapters = chapters;
        this.quotes = quotes;
        this.feed = feed;
    }

    /** A post keeps only its id because every reader must still have access to the live post. */
    public @Nullable Snapshot capture(long sender, MessageContentValidator content) {
        var objectId = content.object();
        var kind = content.kind();

        if (content.postId() != null) {
            feed.requireShareable(sender, content.postId(), kind == MessageKind.QUOTE);

            return null;
        }

        if (objectId == null) {
            return null;
        }

        if (kind == MessageKind.NOVEL) {
            var novel = novels.requireNovel(objectId);

            return new Snapshot(novel.id(), novel.title(), novel.coverImageUrl(), null, null, null, null, null, null, false);
        }

        var quote = kind == MessageKind.QUOTE ? quotes.forSharing(sender, objectId, content.printId()) : null;
        var chapter = chapters.requireChapter(quote == null ? objectId : quote.chapterId());
        var novel = novels.requireNovel(chapter.novelId());
        String excerpt = quote == null ? null : quote.text();

        return new Snapshot(novel.id(), novel.title(), novel.coverImageUrl(), chapter.id(), chapter.chapterNumber(),
                quote == null ? null : objectId, quote == null ? null : quote.blockIndex(), excerpt, content.printId(), false);
    }

    public record Snapshot(long novelId, String novelTitle, @Nullable String coverUrl, @Nullable Long chapterId,
            @Nullable Integer chapterNumber, @Nullable Long quoteId, @Nullable Integer blockIndex, @Nullable String quoteText,
            @Nullable Long printId, boolean spoiler) {}

    public QuoteAnchorResponse anchor(long message, @Nullable MessageShareResponse share, boolean reveal) {
        if (share != null && share.spoilerHidden()) {
            throw new ApiException(MessagingErrorKind.SHARED_QUOTE_HIDDEN);
        }

        if (share != null && share.quotePostId() != null) {
            return quotes.postAnchor(share.quotePostId(), reveal || !share.spoiler());
        }

        if (share == null || share.quoteId() == null) {
            throw MessagingAccessService.unavailable();
        }

        return quotes.messageAnchor(message, reveal || !share.spoiler());
    }

    public Map<Long, Attachment> posts(long viewer, List<PostShare> requested, boolean reveal, boolean preview) {
        var seen = feed.posts(viewer, requested.stream().map(PostShare::postId).distinct().toList(), reveal);

        return requested.stream().collect(Collectors.toMap(PostShare::messageId, share -> {
            var post = seen.get(share.postId());

            if (share.cardOnly() && post != null && !post.takenDown() && !post.deleted()) {
                return new Attachment(null, MessageShareResponse.published(post, preview, share.marked()));
            }

            return new Attachment(MessagePostResponse.of(share.postId(), post, preview, share.marked()), null);
        }));
    }

    public record PostShare(long messageId, long postId, boolean marked, boolean cardOnly) {}

    public record Attachment(@Nullable MessagePostResponse post, @Nullable MessageShareResponse card) {}
}
