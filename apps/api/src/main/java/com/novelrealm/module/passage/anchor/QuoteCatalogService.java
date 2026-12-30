package com.novelrealm.module.passage.anchor;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;

@Service
public class QuoteCatalogService {

    private final ChapterLookupService chapters;
    private final NovelCatalogService novels;
    private final LocatorService locators;

    public QuoteCatalogService(ChapterLookupService chapters, NovelCatalogService novels, LocatorService locators) {
        this.chapters = chapters;
        this.novels = novels;
        this.locators = locators;
    }

    public QuotePlace place(long id) {
        var chapter = chapters.requireChapter(id);
        var book = novels.requireNovel(chapter.novelId());

        return new QuotePlace(chapter, book, locators.locate(List.of(chapter), ChapterResponse::novelId, ChapterResponse::id));
    }

    public Map<Long, QuotePlace> places(Collection<Long> ids) {
        var page = chapters.chaptersByIds(ids);
        var books = novels.novelsByIds(page.values().stream().map(ChapterResponse::novelId).distinct().toList());
        var locations = locators.locate(page.values(), ChapterResponse::novelId, ChapterResponse::id);

        return page.values().stream().collect(Collectors.toMap(ChapterResponse::id, chapter ->
                new QuotePlace(chapter, Objects.requireNonNull(books.get(chapter.novelId())), locations)));
    }

    public void requireChapter(long id) {
        chapters.requireChapter(id);
    }

    public List<Long> currentWorkIds(Collection<Long> ids) {
        return novels.currentWorkIds(ids);
    }

    public List<QuoteCount> counts(Map<Long, Long> byChapter) {
        var page = chapters.chaptersByIds(byChapter.keySet());
        var totals = byChapter.entrySet().stream().collect(Collectors.groupingBy(
                entry -> Objects.requireNonNull(page.get(entry.getKey())).novelId(), Collectors.summingLong(Map.Entry::getValue)));
        var books = novels.novelsByIds(totals.keySet());
        var located = locators.locate(totals.keySet(), id -> id);

        return totals.entrySet().stream().map(entry -> new QuoteCount(Objects.requireNonNull(books.get(entry.getKey())),
                entry.getValue(), located)).toList();
    }

    public record QuotePlace(ChapterResponse chapter, NovelResponse novel, LocatorProjection located) {}

    public record QuoteCount(NovelResponse novel, long count, LocatorProjection located) {}
}
