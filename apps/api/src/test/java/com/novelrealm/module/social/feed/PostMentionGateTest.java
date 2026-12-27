package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresFunctionCallsGateTest.FunctionCalls;
import com.novelrealm.module.discussion.mention.MentionSuggestionService;

@Transactional
class PostMentionGateTest extends SocialFeedControllerFixtureTest {

    @Test
    void theComposerReadsTheWritersRestrictionsOnceForAllMatchingNames() throws Exception {
        readers();
        var checks = new FunctionCalls(jdbc, "social_hidden");

        var names = get(viewer, "/api/social/mention-suggestions?query=Reader");

        assertThat(names).hasSize(MentionSuggestionService.MAX_SUGGESTIONS);
        assertThat(checks.count()).isLessThanOrEqualTo(1);
    }

    @Test
    void discussionSearchSkipsAReaderWhoBlocksTheAuthorAndStopsAfterEightNames() throws Exception {
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Book') RETURNING id")
                .param(author.id()).query(Long.class).single();
        readers();
        jdbc.sql("""
                INSERT INTO social_restriction(owner_id, member_id, kind)
                SELECT id, ?, 'BLOCK' FROM users WHERE pseudo IN ('Reader100', 'Reader101')
                """).param(author.id()).update();
        var checks = new FunctionCalls(jdbc, "social_in_audience");

        var names = get(viewer, POSTS + "/" + post + "/mention-suggestions?query=Reader");

        assertThat(names).hasSize(MentionSuggestionService.MAX_SUGGESTIONS);
        assertThat(names.at("/0/pseudo").asString()).isEqualTo("Reader102");
        assertThat(checks.count()).isLessThanOrEqualTo(11);
    }

    private void readers() {
        jdbc.sql("""
                INSERT INTO users(pseudo, email, created_at, updated_at)
                SELECT 'Reader' || i, 'reader' || i || '@example.test', now(), now() FROM generate_series(100, 199) i
                """).update();
    }
}
