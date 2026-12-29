package com.novelrealm.module.social.like;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;
import com.novelrealm.platform.web.PageResponse;

@RestController
@RequestMapping("/api/social")
class PostLikeController {

    private static final String FIRST_PAGE = "0";
    private static final String DEFAULT_PAGE_SIZE = "20";

    private final HttpServletRequest request;
    private final PostLikeService likes;

    PostLikeController(HttpServletRequest request, PostLikeService likes) {
        this.request = request;
        this.likes = likes;
    }

    @GetMapping("/posts/{id}/likes")
    PageResponse<LikerResponse> ofPost(@PathVariable long id, @RequestParam(defaultValue = FIRST_PAGE) int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) int size, @RequestParam(defaultValue = "false") boolean reveal) {
        return likes.ofPost(reader(reveal), id, PageResponse.boundedRequest(page, size));
    }

    @GetMapping("/comments/{id}/likes")
    PageResponse<LikerResponse> ofComment(@PathVariable long id, @RequestParam(defaultValue = FIRST_PAGE) int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) int size, @RequestParam(defaultValue = "false") boolean reveal) {
        return likes.ofComment(reader(reveal), id, PageResponse.boundedRequest(page, size));
    }

    private Reader reader(boolean reveal) {
        return new Reader(request.getUserPrincipal().getName(), reveal);
    }
}
