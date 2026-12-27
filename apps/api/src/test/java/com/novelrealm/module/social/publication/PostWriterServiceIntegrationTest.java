package com.novelrealm.module.social.publication;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.social.feed.SocialFeedControllerPublicationFixtureTest;

class PostWriterServiceIntegrationTest extends SocialFeedControllerPublicationFixtureTest {

    @Test
    void changingTheBookKeepsTheDiscussionAndAReplayDoesNotAdvanceTheClockOrConsumeQuota() throws Exception {
        var original = publish(author, "note", Map.of("text", "Old"), 201);
        String path = POSTS + "/" + original.get("id").asLong();
        call(viewer, "POST", path + "/replies", Map.of("body", "Answer"), 201);
        call(viewer, "PUT", path + "/reaction", null, 200);
        assertThat(original.get("edited").asBoolean()).isFalse();
        assertThat(original.get("updatedAt")).isEqualTo(original.get("publishedAt"));

        var draft = Map.of("text", "  New  ", "spoiler", true, "chapterId", chapter);
        var edited = call(author, "PATCH", path, draft, 200);
        assertThat(edited.at("/content/text").asString()).isEqualTo("New");
        assertThat(edited.at("/book/novelId").asLong()).isEqualTo(novel);
        assertThat(edited.at("/book/chapterId").asLong()).isEqualTo(chapter);
        assertThat(edited.get("edited").asBoolean()).isTrue();
        assertThat(edited.get("spoiler").asBoolean()).isTrue();
        assertThat(edited.get("reactionCount").asLong()).isOne();
        assertThat(edited.get("replyCount").asLong()).isOne();
        assertThat(edited.get("publishedAt")).isEqualTo(original.get("publishedAt"));
        assertThat(edited.get("updatedAt")).isNotEqualTo(original.get("updatedAt"));
        assertThat(call(author, "PATCH", path, draft, 200)).isEqualTo(edited);
        assertThat(publish(author, "note", Map.of("text", "Old"), 201)).isEqualTo(edited);
        assertThat(jdbc.sql("SELECT used FROM community_usage WHERE user_id = ? AND action = 'POST'")
                .param(author.id()).query(Integer.class).single()).isEqualTo(2);

        var plain = call(author, "PATCH", path, Map.of("text", "Plain"), 200);
        assertThat(plain.get("book").isNull()).isTrue();
        assertThat(plain.get("spoiler").asBoolean()).isTrue();
        assertThat(get(viewer, path).get("edited").asBoolean()).isTrue();
    }

    @Test
    void aPostMustStayReadableAndOnlyItsAuthorCanChangeItWhileLive() throws Exception {
        var original = publish(author, "note", Map.of("text", "Old"), 201);
        String path = POSTS + "/" + original.get("id").asLong();
        var draft = Map.of("text", "New");
        call(viewer, "PATCH", path, draft, 404);
        call(author, "PATCH", path, Map.of("text", "  ", "novelId", novel), 400);
        call(author, "PATCH", path, Map.of("text", "\u00a0 \u202f"), 400);
        call(author, "PATCH", path, Map.of("text", "x".repeat(1001)), 400);
        call(author, "PATCH", path, Map.of("text", "X", "novelId", novel + 1, "chapterId", chapter), 400);
        call(author, "PATCH", path, Map.of("text", "X", "chapterId", Long.MAX_VALUE), 404);
        assertThat(get(author, path)).isEqualTo(original);

        var team = member("Staff", "safety@example.test");
        call(team, "PUT", "/api/admin/social/posts/" + original.get("id").asLong() + "/hidden", null, 204);
        call(author, "PATCH", path, draft, 404);
        call(author, "DELETE", path, null, 204);
        call(author, "PATCH", path, draft, 404);
    }

    @Test
    void aModeratorAnchorAndTheReportedWordsSurviveAnEdit() throws Exception {
        var team = member("Staff", "safety@example.test");
        var original = publish(author, "note", Map.of("text", "Original", "novelId", novel), 201);
        long id = original.get("id").asLong();
        String path = POSTS + "/" + id;
        call(viewer, "POST", path + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        long report = jdbc.sql("SELECT id FROM social_report WHERE post_id = ?").param(id).query(Long.class).single();
        call(author, "PATCH", path, Map.of("text", "Changed", "novelId", novel), 200);

        var detail = get(team, "/api/admin/moderation/cases/" + report);
        assertThat(detail.at("/summary/excerpt").asString()).isEqualTo("Original");
        assertThat(detail.toString()).doesNotContain("Changed");
        call(team, "PUT", "/api/admin/social/posts/" + id + "/chapter", Map.of("chapterId", chapter), 204);
        var edited = call(author, "PATCH", path, Map.of("text", "Again", "spoiler", false), 200);

        assertThat(edited.at("/book/chapterId").asLong()).isEqualTo(chapter);
        assertThat(edited.at("/content/text").asString()).isEqualTo("Again");
        call(viewer, "GET", path, null, 404);
    }

    @Test
    void theReportKeepsTheCaptionGifAndMentionAfterEditingAndWithdrawal() throws Exception {
        var draft = Map.of("text", "Hey @" + neighbor.pseudo(), "mentionedUserIds", List.of(neighbor.id()),
                "gifUrl", "https://klipy.com/greeting.gif");
        long id = publish(author, "greeting", draft, 201).get("id").asLong();
        String path = POSTS + "/" + id;
        call(viewer, "POST", path + "/replies", Map.of("body", "Answer"), 201);
        call(viewer, "POST", path + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        call(author, "PATCH", path, Map.of("text", "Changed"), 200);
        call(author, "DELETE", path, null, 204);

        var evidence = jdbc.sql("""
                SELECT evidence ->> 'body' AS caption, evidence ->> 'gif_url' AS gif,
                    evidence #>> '{mentions,0,handle}' AS handle FROM social_report WHERE target_id = ? AND kind = 'POST'
                """).param(id).query().singleRow();
        assertThat(evidence).containsEntry("caption", draft.get("text")).containsEntry("gif", draft.get("gifUrl"))
                .containsEntry("handle", neighbor.pseudo());
        assertThat(jdbc.sql("SELECT gif_url IS NULL AND gif_preview_url IS NULL FROM social_post WHERE id = ?")
                .param(id).query(Boolean.class).single()).isTrue();
    }

    @Test
    void attachmentsStayPutAndAQuoteOrReviewKeepsItsOwnBook() throws Exception {
        long quote = privateQuote(chapter);
        String path = POSTS + "/" + publish(author, "quote", Map.of("quoteId", quote), 201).get("id").asLong();
        String review = publishReview("Good");
        long other = chapter(2);

        call(author, "PATCH", path, Map.of("novelId", novel + 1), 400);
        call(author, "PATCH", path, Map.of("chapterId", other), 400);
        call(author, "PATCH", review, Map.of("novelId", novel + 1), 400);
        assertThat(call(author, "PATCH", path, Map.of("text", "Title"), 200).at("/content/quoteId").asLong()).isEqualTo(quote);
        assertThat(call(author, "PATCH", review, Map.of("chapterId", other), 200).at("/book/chapterId").asLong()).isEqualTo(other);

        String url = "https://klipy.com/keep.gif";
        var gif = publish(author, "gif", Map.of("text", "Title", "gifUrl", url), 201);
        var edited = call(author, "PATCH", POSTS + "/" + gif.get("id").asLong(),
                Map.of("text", "", "gifUrl", "https://klipy.com/change.gif"), 200);
        assertThat(edited.at("/content/text").isNull()).isTrue();
        assertThat(edited.at("/content/gif/url").asString()).isEqualTo(url);
    }

    @Test
    void twoWritersReplaceTheWholePostIncludingItsMention() throws Exception {
        String path = POSTS + "/" + publish(author, "race", Map.of("text", "Old"), 201).get("id").asLong();
        var first = Map.of("text", "A @" + viewer.pseudo(), "spoiler", true, "chapterId", chapter,
                "mentionedUserIds", List.of(viewer.id()));
        var second = Map.of("text", "B @" + neighbor.pseudo(), "spoiler", false,
                "mentionedUserIds", List.of(neighbor.id()));

        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var edits = pool.invokeAll(List.<Callable<JsonNode>>of(() -> call(author, "PATCH", path, first, 200),
                    () -> call(author, "PATCH", path, second, 200)));
            var a = edits.getFirst().get();
            var b = edits.getLast().get();
            assertThat(a.at("/content/mentions/0/userId").asLong()).isEqualTo(viewer.id());
            assertThat(a.at("/book/chapterId").asLong()).isEqualTo(chapter);
            assertThat(a.get("spoiler").asBoolean()).isTrue();
            assertThat(b.at("/content/mentions/0/userId").asLong()).isEqualTo(neighbor.id());
            assertThat(b.get("book").isNull()).isTrue();
            assertThat(b.get("spoiler").asBoolean()).isFalse();
            assertThat(get(author, path)).isIn(a, b);
        }
    }
}
