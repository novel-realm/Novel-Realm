package com.novelrealm.module.social.suggestion;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.social.conversation.PostMentionService;
import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api")
class MemberSuggestionController {

    private final MemberSuggestionService suggestions;
    private final PostMentionService mentions;

    MemberSuggestionController(MemberSuggestionService suggestions, PostMentionService mentions) {
        this.suggestions = suggestions;
        this.mentions = mentions;
    }

    @GetMapping("/social/mention-suggestions")
    List<MentionSuggestionResponse> postMentionSuggestions(@RequestParam(defaultValue = "") String query, Authentication auth) {
        return mentions.suggest(auth.getName(), query);
    }

    @GetMapping("/members/suggestions")
    CursorPageResponse<MemberSuggestionResponse> suggestions(@RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        return suggestions.suggestions(auth.getName(), cursor, limit);
    }

    @GetMapping("/members/{id}/suggestions")
    List<MemberSuggestionResponse> similar(@PathVariable long id, @RequestParam(defaultValue = "12") int limit,
            Authentication auth) {
        return suggestions.similar(auth.getName(), id, limit);
    }

    @PutMapping("/me/suggestion-dismissals/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(@PathVariable long memberId, Authentication auth) {
        suggestions.dismiss(auth.getName(), memberId);
    }

    @DeleteMapping("/me/suggestion-dismissals/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void restore(@PathVariable long memberId, Authentication auth) {
        suggestions.restore(auth.getName(), memberId);
    }
}
