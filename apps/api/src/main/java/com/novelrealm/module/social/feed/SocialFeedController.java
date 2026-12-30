package com.novelrealm.module.social.feed;

import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api")
class SocialFeedController {

    private final SocialFeedService feed;

    SocialFeedController(SocialFeedService feed) {
        this.feed = feed;
    }

    @GetMapping("/social/feed")
    CursorPageResponse<SocialPostResponse> feed(
            @Parameter(schema = @Schema(allowableValues = {"following", "community"})) @RequestParam(defaultValue = "following") String scope,
            @RequestParam(required = false) @Nullable String cursor, @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return feed.feed(auth.getName(), scope, cursor, limit);
    }

    @GetMapping("/members/{id}/posts")
    CursorPageResponse<SocialPostResponse> memberPosts(@PathVariable long id, @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, @RequestParam(required = false) @Nullable List<SocialPostKind> kind,
            @RequestParam(defaultValue = "false") boolean preview, Authentication auth) {
        return feed.byMember(auth.getName(), id, new MemberPostsRequest(kind, cursor, limit, preview));
    }

    @GetMapping("/social/posts/{id}")
    SocialPostResponse post(@PathVariable long id, @RequestParam(defaultValue = "false") boolean preview, Authentication auth) {
        return preview ? feed.preview(auth.getName(), id) : feed.post(auth.getName(), id, false);
    }

    @GetMapping("/social/posts/{id}/profile-quote")
    SocialPostResponse profileQuote(@PathVariable long id, @RequestParam(defaultValue = "false") boolean preview,
            @RequestParam(defaultValue = "false") boolean reveal, Authentication auth) {
        return feed.profileQuote(auth.getName(), id, preview, reveal);
    }

    @PostMapping("/social/posts/{id}/reveal")
    SocialPostResponse reveal(@PathVariable long id, Authentication auth) {
        return feed.post(auth.getName(), id, true);
    }
}
