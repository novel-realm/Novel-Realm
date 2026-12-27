package com.novelrealm.module.passage.annotation;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;

/** The words and marks an author can change, and the GIF that stays until the comment is withdrawn. */
@MappedSuperclass
public abstract class PassageContentEntity {

    @Column(columnDefinition = "TEXT")
    String body;

    @Column(name = "is_spoiler", nullable = false)
    private boolean isSpoiler;

    @Column(nullable = false)
    private boolean edited;

    @Column(name = "moderator_spoiler", insertable = false, updatable = false)
    private boolean moderatorSpoiler;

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

    /** Only the author's own mark can change here. */
    public void markSpoiler(boolean spoiler) {
        this.isSpoiler = spoiler;
    }

    public boolean revise(String text, @Nullable Boolean mark, boolean mentioned) {
        if (!mentioned && text.equals(body) && (mark == null || mark == isSpoiler)) {
            return false;
        }

        body = text;
        edited = true;

        if (mark != null) {
            markSpoiler(mark);
        }

        return true;
    }

    public boolean isEdited() {
        return edited;
    }

    public void attachGif(GifAttachment gif) {
        this.gifUrl = gif.url();
        this.gifPreviewUrl = gif.previewUrl();
        this.gifId = gif.providerId();
        this.gifWidth = gif.width();
        this.gifHeight = gif.height();
    }

    void clearContent() {
        this.body = "";
        this.gifUrl = null;
        this.gifPreviewUrl = null;
        this.gifId = null;
        this.gifWidth = null;
        this.gifHeight = null;
    }

    public boolean isSpoiler() {
        return isSpoiler || moderatorSpoiler;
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
}
