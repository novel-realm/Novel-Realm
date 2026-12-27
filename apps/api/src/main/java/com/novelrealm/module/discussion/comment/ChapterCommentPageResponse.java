package com.novelrealm.module.discussion.comment;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;
import org.springframework.data.domain.Page;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A page of the threads under a chapter, as a page of any list, with the number of live messages of the chapter,
 * replies included, on the first page: the reader shows the total with the threads without asking for it apart. The
 * contract keeps the name the page had before it carried the total, which the clients already know, and the total is
 * left out when there is none, so a client may count on it as little as on an API that predates it.
 *
 * @param total every live message of the chapter the reader may see, on the first page only; absent on the next ones
 */
@Schema(name = "PageResponseChapterCommentResponse")
@NamedInterface("thread")
public record ChapterCommentPageResponse(
        List<ChapterCommentResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Long total
) {

    /** The response of a page of threads mapped to response records, with the {@code total} of the chapter. */
    public static ChapterCommentPageResponse from(Page<ChapterCommentResponse> page, @Nullable Long total) {
        return new ChapterCommentPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                total);
    }
}
