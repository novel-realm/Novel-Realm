package com.novelrealm.module.passage.annotation;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.CommentProjection;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;

/**
 * Something a reader attaches to a passage of a chapter: a quote, a reaction or a comment. They share one table
 * because they share the anchor, a block index and the hash of its text: the index alone shifts when a chapter is
 * ingested again with one block more, the hash finds the block elsewhere or tells that it is gone.
 *
 * <p>The quoted text is frozen when it is captured, so that a quote stays readable after its chapter changed; a comment
 * keeps the start of its block for the same reason.
 */
@Entity
@Table(name = "passage_annotation")
public class PassageAnnotationEntity implements CommentProjection {

    public static final int MAX_QUOTED_LENGTH = 500;
    public static final int MAX_EXCERPT_LENGTH = 150;

    /** Half of a chapter comment: these messages show in a panel hooked to one line of the text. */
    public static final int MAX_BODY_LENGTH = 1_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chapter_id", nullable = false)
    private Long chapterId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "block_index", nullable = false)
    private int blockIndex;

    @Column(name = "text_hash", nullable = false, length = 32)
    private String textHash;

    @Column(name = "prev_hash", length = 32)
    private @Nullable String prevHash;

    @Column(name = "next_hash", length = 32)
    private @Nullable String nextHash;

    @Column(length = MAX_EXCERPT_LENGTH)
    private @Nullable String excerpt;

    @Column(name = "start_offset", nullable = false)
    private int startOffset;

    @Column(name = "end_offset", nullable = false)
    private int endOffset;

    @Embedded
    private @Nullable QuoteSpan quoteSpan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PassageAnnotationKind kind;

    @Column(name = "quoted_text", columnDefinition = "TEXT")
    private String quotedText;

    @Column(length = 16)
    private String emoji;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(name = "is_private", nullable = false)
    private boolean isPrivate = true;

    @Column(name = "is_spoiler", nullable = false)
    private boolean isSpoiler;

    @Column(name = "gif_url", length = 500)
    private @Nullable String gifUrl;

    @Column(name = "gif_preview_url", length = 500)
    private @Nullable String gifPreviewUrl;

    @Column(name = "gif_id", length = 100)
    private @Nullable String gifId;

    @Column(name = "gif_width")
    private @Nullable Integer gifWidth;

    @Column(name = "gif_height")
    private @Nullable Integer gifHeight;

    /** The root comment of the thread, or null when this one opens it: threads are one level deep. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private @Nullable PassageAnnotationEntity parent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deleted_at")
    private @Nullable Instant deletedAt;

    // Set by the team beside deletedAt, on a message it can bring back.
    @Column(name = "hidden_at")
    private @Nullable Instant hiddenAt;

    protected PassageAnnotationEntity() {
    }

    public static PassageAnnotationEntity quote(Long userId, Anchor anchor, Quotation quotation) {
        PassageAnnotationEntity annotation = anchored(PassageAnnotationKind.QUOTE, userId, anchor);
        annotation.startOffset = quotation.startOffset();
        annotation.endOffset = quotation.endOffset();
        annotation.quotedText = quotation.text();
        annotation.quoteSpan = quotation.span();

        return annotation;
    }

    /** A public comment on the whole anchored block, or a reply to the root comment {@code parent}. */
    public static PassageAnnotationEntity comment(
            Long userId, Anchor anchor, @Nullable PassageAnnotationEntity parent, String body) {
        PassageAnnotationEntity annotation = anchored(PassageAnnotationKind.COMMENT, userId, anchor);
        annotation.parent = parent;
        annotation.body = body;
        annotation.isPrivate = false;

        return annotation;
    }

    /** An emoji on a block, public since it feeds the counts of the margin. */
    public static PassageAnnotationEntity reaction(Long userId, Anchor anchor, String emoji) {
        PassageAnnotationEntity annotation = anchored(PassageAnnotationKind.REACTION, userId, anchor);
        annotation.emoji = emoji;
        annotation.isPrivate = false;

        return annotation;
    }

    private static PassageAnnotationEntity anchored(PassageAnnotationKind kind, Long userId, Anchor anchor) {
        PassageAnnotationEntity annotation = new PassageAnnotationEntity();
        annotation.kind = kind;
        annotation.userId = userId;
        annotation.chapterId = anchor.chapterId();
        annotation.blockIndex = anchor.blockIndex();
        annotation.textHash = anchor.textHash();
        annotation.prevHash = anchor.prevHash();
        annotation.nextHash = anchor.nextHash();

        return annotation;
    }

    /** The start of the block a comment hangs on, shown in its place once the block is gone; null when unknown. */
    public void keepExcerpt(@Nullable String excerpt) {
        this.excerpt = excerpt;
    }

    /** A quote's author marks it as a spoiler, or takes the mark back, at any time: its publication follows. */
    public void markSpoiler(boolean spoiler) {
        this.isSpoiler = spoiler;
    }

    public void attachGif(GifAttachment gif) {
        this.gifUrl = gif.url();
        this.gifPreviewUrl = gif.previewUrl();
        this.gifId = gif.providerId();
        this.gifWidth = gif.width();
        this.gifHeight = gif.height();
    }

    /** Keep the anchor and spoiler mark of the thread for its surviving replies. */
    public void softDelete() {
        this.deletedAt = Instant.now();
        this.hiddenAt = null;
        this.body = "";
        this.gifUrl = null;
        this.gifPreviewUrl = null;
        this.gifId = null;
        this.gifWidth = null;
        this.gifHeight = null;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** The author can still withdraw a message the team hid, which nothing brings back then. */
    public boolean isWithdrawable() {
        return deletedAt == null || hiddenAt != null;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Anchor anchor() {
        return new Anchor(chapterId, blockIndex, textHash, prevHash, nextHash);
    }

    public Long getId() {
        return id;
    }

    public Long getChapterId() {
        return chapterId;
    }

    public Long getUserId() {
        return userId;
    }

    public int getBlockIndex() {
        return blockIndex;
    }

    public String getTextHash() {
        return textHash;
    }

    public @Nullable String getExcerpt() {
        return excerpt;
    }

    public int getStartOffset() {
        return startOffset;
    }

    public int getEndOffset() {
        return endOffset;
    }

    public @Nullable QuoteSpan getQuoteSpan() {
        return quoteSpan;
    }

    public PassageAnnotationKind getKind() {
        return kind;
    }

    public String getQuotedText() {
        return quotedText;
    }

    public String getEmoji() {
        return emoji;
    }

    public String getBody() {
        return body;
    }

    public boolean isSpoiler() {
        return isSpoiler;
    }

    public @Nullable String getGifUrl() {
        return gifUrl;
    }

    public @Nullable String getGifPreviewUrl() {
        return gifPreviewUrl;
    }

    /** The key under which a reader keeps this GIF among their favourites, null when it cannot be one. */
    public @Nullable String getGifFavoriteKey() {
        return GifAttachment.favoriteKey(gifUrl, gifId);
    }

    public @Nullable Integer getGifWidth() {
        return gifWidth;
    }

    public @Nullable Integer getGifHeight() {
        return gifHeight;
    }

    public @Nullable PassageAnnotationEntity getParent() {
        return parent;
    }

    /** The comment that opens the thread: this one when it is a root, its parent otherwise. */
    public PassageAnnotationEntity getThreadRoot() {
        return parent == null ? this : parent;
    }

    public boolean isRoot() {
        return parent == null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** A block by its index when written and the hash of its text, then those of its neighbours, absent at the ends. */
    public record Anchor(
            Long chapterId, int blockIndex, String textHash, @Nullable String prevHash, @Nullable String nextHash) {
    }

    @Embeddable
    public record QuoteSpan(
            @Column(name = "end_block_index") Integer endBlockIndex,
            @Column(name = "quote_range_hash", length = 32) String hash) {
    }

    public record Quotation(int startOffset, int endOffset, String text, @Nullable QuoteSpan span) {
    }
}
