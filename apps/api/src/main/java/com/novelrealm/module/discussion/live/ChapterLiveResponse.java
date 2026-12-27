package com.novelrealm.module.discussion.live;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.SourceKind;

/**
 * The data of the event {@code discussion} of the live stream of a chapter: which part of its discussion changed. No
 * content travels: the client fetches again what it shows of that kind.
 *
 * @param chapterId  the chapter, which tells the chapters apart on a stream of a device that follows several
 * @param blockIndex always null, every passage being fetched again; kept for the installed apps, which read it so
 */
public record ChapterLiveResponse(Long chapterId, @Schema(implementation = SourceKind.Chapter.class) SourceKind kind,
        @Nullable Integer blockIndex) {

    static ChapterLiveResponse from(DiscussionChangedEvent event) {
        return new ChapterLiveResponse(event.chapterId(), event.kind(), null);
    }
}
