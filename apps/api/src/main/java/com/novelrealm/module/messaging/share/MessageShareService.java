package com.novelrealm.module.messaging.share;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    /**
     * The card a message keeps of a novel, a chapter or a quote. A post keeps none, since every reader of the message
     * reads it live with their own rights: its sender must only be able to see it now.
     */
    public @Nullable MessageShareResponse capture(long sender, MessageKind kind, long objectId) {
        if (kind == MessageKind.POST) {
            var post = feed.posts(sender, List.of(objectId), true).get(objectId);

            if (post == null || post.takenDown() || post.deleted()) {
                throw MessagingAccessService.unavailable();
            }

            return null;
        }

        if (kind == MessageKind.NOVEL) {
            var novel = novels.requireNovel(objectId);

            return new MessageShareResponse(novel.id(), novel.title(), novel.coverImageUrl(), null, null, null, null, null, false,
                    false, null, null);
        }

        var quote = kind == MessageKind.QUOTE ? quotes.forSharing(sender, objectId) : null;
        var anchor = quote == null ? null : quote.anchor();
        var chapter = chapters.requireChapter(anchor == null ? objectId : anchor.chapterId());
        var novel = novels.requireNovel(chapter.novelId());
        String excerpt = quote == null ? null : quote.text();

        return new MessageShareResponse(novel.id(), novel.title(), novel.coverImageUrl(), chapter.id(), chapter.chapterNumber(),
                anchor == null ? null : objectId, anchor != null && anchor.alive() ? anchor.blockIndex() : null, excerpt, false,
                false, null, null);
    }

    public QuoteAnchorResponse anchor(long owner, @Nullable MessageShareResponse share) {
        if (share != null && share.spoilerHidden()) {
            throw new ApiException(MessagingErrorKind.SHARED_QUOTE_HIDDEN);
        }

        if (share == null || share.quoteId() == null) {
            throw MessagingAccessService.unavailable();
        }

        return quotes.resolveAnchor(owner, share.quoteId());
    }

    /**
     * The posts the messages share, by message, as the viewer may see them now. A post passes the Fil's own gate,
     * {@code spoiler_open}, never veiled for the sender of the message, nor once the viewer asked to reveal it.
     */
    public Map<Long, MessagePostResponse> posts(long viewer, List<PostShare> requested) {
        var result = new HashMap<Long, MessagePostResponse>();

        for (boolean reveal : new boolean[] {false, true}) {
            var batch = requested.stream().filter(share -> share.reveal() == reveal).toList();
            var seen = feed.posts(viewer, batch.stream().map(PostShare::postId).distinct().toList(), reveal);

            batch.forEach(share -> result.put(share.messageId(), MessagePostResponse.of(share.postId(), seen.get(share.postId()))));
        }

        return result;
    }

    /** A message that shares a post, and whether its viewer sees the post unveiled whatever their progress. */
    public record PostShare(long messageId, long postId, boolean reveal) {}
}
