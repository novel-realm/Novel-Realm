package com.novelrealm.platform.web;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/** A page of a paginated list: its content, its position and the size of the whole list. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    /** JPA offsets and the number of rows fetched to merge lists must both fit an integer. */
    public static PageRequest boundedRequest(int page, int size) {
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50));

        if (request.getOffset() + request.getPageSize() > Integer.MAX_VALUE) {
            throw new ApiException(ErrorKind.Platform.INVALID_PARAMETER, Map.of("name", "page"));
        }

        return request;
    }

    /** The response of a Spring Data page whose content is already mapped to response records. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
