package com.novelrealm.module.catalog.locator;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The locators every response of the community carries for the works and chapters it names: one query for all the
 * chapters of a response, one for all the works it names without a chapter, never one per row.
 */
@Service
public class LocatorService {

    private final LocatorRepository locators;

    LocatorService(LocatorRepository locators) {
        this.locators = locators;
    }

    /**
     * Where each work is read, by the id asked: an id a merge absorbed answers the work that holds its editions now. A
     * work that no longer exists, or has no edition, has no entry.
     */
    @Transactional(readOnly = true)
    public Map<Long, NovelRefResponse> novels(Collection<Long> novelIds) {
        return novelIds.isEmpty() ? Map.of() : locators.novels(novelIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().novel()));
    }

    /**
     * Where each of these editions is read, by the id asked: a member's own novels name the edition they read, which
     * a merge moves without changing its id. An edition that does not exist has no entry.
     */
    @Transactional(readOnly = true)
    public Map<Long, NovelRefResponse> editions(Collection<Long> editionIds) {
        return editionIds.isEmpty() ? Map.of() : locators.editions(editionIds);
    }

    @Transactional(readOnly = true)
    public <T> LocatorProjection locate(Collection<T> items, Function<T, @Nullable Long> novelOf) {
        return locate(items, novelOf, item -> null);
    }

    /**
     * The locators of the books the items of one response name: the chapters first, each with the edition that holds
     * it, then the default edition of the works named by the items whose chapter is unknown or absent.
     */
    @Transactional(readOnly = true)
    public <T> LocatorProjection locate(
            Collection<T> items, Function<T, @Nullable Long> novelOf, Function<T, @Nullable Long> chapterOf) {
        Set<Long> chapterIds = idsOf(items, chapterOf);
        Map<Long, LocatorProjection.ChapterPlace> chapters =
                chapterIds.isEmpty() ? Map.of() : locators.chapters(chapterIds);
        Set<Long> novelIds = idsOf(items.stream().filter(item -> !located(chapters, chapterOf.apply(item))).toList(),
                novelOf);

        if (chapters.isEmpty() && novelIds.isEmpty()) {
            return LocatorProjection.NONE;
        }

        return new LocatorProjection(novelIds.isEmpty() ? Map.of() : locators.novels(novelIds), chapters);
    }

    private static boolean located(Map<Long, LocatorProjection.ChapterPlace> chapters, @Nullable Long chapterId) {
        return chapterId != null && chapters.containsKey(chapterId);
    }

    private static <T> Set<Long> idsOf(Collection<T> items, Function<T, @Nullable Long> id) {
        return items.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }
}
