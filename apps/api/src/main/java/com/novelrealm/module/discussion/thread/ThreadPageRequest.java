package com.novelrealm.module.discussion.thread;

import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;

import com.novelrealm.platform.web.PageResponse;

/** A page of threads under a chapter or post. */
public record ThreadPageRequest(@Nullable String sort, Integer page, Integer size) {

    private static final int DEFAULT_PAGE_SIZE = 10;

    public ThreadPageRequest(@Nullable String sort, @Nullable Integer page, @Nullable Integer size) {
        this.sort = sort;
        this.page = Objects.requireNonNullElse(page, 0);
        this.size = Objects.requireNonNullElse(size, DEFAULT_PAGE_SIZE);
    }

    public PageRequest bounded() {
        return PageResponse.boundedRequest(page, size);
    }

    public boolean discussed() {
        return order() == ThreadSort.DISCUSSED;
    }

    ThreadSort order() {
        return ThreadSort.fromParameter(sort);
    }
}
