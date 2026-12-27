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
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.passage.quote.QuoteAnchorResponse;
import com.novelrealm.module.passage.quote.QuoteService;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.platform.web.ApiException;

@Service
public class MessageShareService {

    private final NovelCatalogService novels;
    private final ChapterLookupService chapters;
    private final QuoteService quotes;
    private final SocialFeedService feed;

    MessageShareService(NovelCatalogService novels, ChapterLookupService chapters, QuoteService quotes, SocialFeedService feed) {
        this.novels = novels;
        this.chapters = chapters;
        this.quotes = quotes;
        this.feed = feed;
    }

    /** A post keeps only its id because every reader must still have access to the live post. */
    public @Nullable Snapshot capture(long sender, MessageKind kind, long objectId) {
        if (kind == MessageKind.POST) {
            var post = feed.posts(sender, List.of(objectId), false).get(objectId);

            if (post == null || post.takenDown() || post.deleted()) {
                throw MessagingAccessService.unavailable();
            }

            return null;
        }

        if (kind == MessageKind.NOVEL) {
            var novel = novels.requireNovel(objectId);

            return new Snapshot(novel.id(), novel.title(), novel.coverImageUrl(), null, null, null, null, null);
        }

        var quote = kind == MessageKind.QUOTE ? quotes.forSharing(sender, objectId) : null;
        var anchor = quote == null ? null : quote.anchor();
        var chapter = chapters.requireChapter(anchor == null ? objectId : anchor.chapterId());
        var novel = novels.requireNovel(chapter.novelId());
        String excerpt = quote == null ? null : quote.text();

        return new Snapshot(novel.id(), novel.title(), novel.coverImageUrl(), chapter.id(), chapter.chapterNumber(),
                anchor == null ? null : objectId, anchor != null && anchor.alive() ? anchor.blockIndex() : null, excerpt);
    }

    public record Snapshot(long novelId, String novelTitle, @Nullable String coverUrl, @Nullable Long chapterId,
            @Nullable Integer chapterNumber, @Nullable Long quoteId, @Nullable Integer blockIndex, @Nullable String quoteText) {}

    public QuoteAnchorResponse anchor(long owner, @Nullable MessageShareResponse share, boolean reveal) {
        if (share != null && share.spoilerHidden()) {
            throw new ApiException(MessagingErrorKind.SHARED_QUOTE_HIDDEN);
        }

        if (share == null || share.quoteId() == null) {
            throw MessagingAccessService.unavailable();
        }

        return quotes.resolveAnchor(owner, share.quoteId(), reveal || !share.spoiler());
    }

    public Map<Long, MessagePostResponse> posts(long viewer, List<PostShare> requested, boolean reveal, boolean preview) {
        var seen = feed.posts(viewer, requested.stream().map(PostShare::postId).distinct().toList(), reveal);

        return requested.stream().collect(Collectors.toMap(PostShare::messageId, share -> MessagePostResponse.of(
                share.postId(), seen.get(share.postId()), preview, share.marked())));
    }

    public record PostShare(long messageId, long postId, boolean marked) {}
}
