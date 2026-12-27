package com.novelrealm.module.catalog.locator;

import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * The locators of the works and chapters one response names, read together by {@link LocatorService#locate}. A work or
 * a chapter it could not locate has none, and the response carries null in its place.
 */
public final class LocatorProjection {

    public static final LocatorProjection NONE = new LocatorProjection(Map.of(), Map.of());

    private final Map<Long, NovelPlace> novels;
    private final Map<Long, ChapterPlace> chapters;

    LocatorProjection(Map<Long, NovelPlace> novels, Map<Long, ChapterPlace> chapters) {
        this.novels = novels;
        this.chapters = chapters;
    }

    /** The default edition of the work, after the merges that absorbed it. */
    public @Nullable NovelRefResponse novel(@Nullable Long novelId) {
        return novel(novelId, null);
    }

    /**
     * The edition the chapter belongs to when one is named, since the hashes of its passages belong to the text of that
     * edition; otherwise the default edition of the work.
     */
    public @Nullable NovelRefResponse novel(@Nullable Long novelId, @Nullable Long chapterId) {
        var book = book(novelId, chapterId);

        return book == null ? null : book.novel();
    }

    /** The author and edition of the same work, even when a message names an absorbed work. */
    public @Nullable NovelPlace book(@Nullable Long novelId, @Nullable Long chapterId) {
        ChapterPlace place = chapterId == null ? null : chapters.get(chapterId);

        if (place != null) {
            return place.book();
        }

        return novelId == null ? null : novels.get(novelId);
    }

    public @Nullable ChapterRefResponse chapter(@Nullable Long chapterId) {
        ChapterPlace place = chapterId == null ? null : chapters.get(chapterId);

        return place == null ? null : place.chapter();
    }

    public @Nullable ChapterRefResponse chapter(@Nullable Long chapterId, boolean showTitle) {
        var chapter = chapter(chapterId);

        return chapter == null || showTitle ? chapter : chapter.untitled();
    }

    public record NovelPlace(NovelRefResponse novel, String author) {}

    record ChapterPlace(NovelPlace book, ChapterRefResponse chapter) {}
}
