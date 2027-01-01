package com.novelrealm.module.catalog.chapter;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * A chapter without its text, which can be large.
 *
 * @param novelId     the work of its edition
 * @param editionId   the edition it belongs to
 * @param address     its address at the source of its edition, as a report kept it
 * @param createdAt   when the server learnt of it
 * @param publishedAt when its source published it, as the report gave it; null when the source does not say
 */
public record ChapterResponse(Long id, Long novelId, Long editionId, Integer chapterNumber, String title,
        String address, Instant createdAt, @Nullable Instant publishedAt) {

    /** A chapter whose source gives no publication date. */
    public ChapterResponse(Long id, Long novelId, Long editionId, Integer chapterNumber, String title,
            String address, Instant createdAt) {
        this(id, novelId, editionId, chapterNumber, title, address, createdAt, null);
    }
}
