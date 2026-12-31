package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.read.NotificationReadEvent;

@RecordApplicationEvents
class SpoilerMarkGateTest extends SocialFeedControllerFixtureTest {

    private static final String HASH = "0123456789abcdef";
    private static final String MODERATION = "/api/admin/moderation";

    @Test
    void aChapterMarkProtectsRepliesUntilRemovedEvenForAnInstalledApp(@Autowired ApplicationEvents events) throws Exception {
        String path = "/api/chapters/" + chapter + "/comments";
        var draft = Map.of("body", "Ending", "spoiler", true);
        var sent = exchange(author, "POST", path, draft, 201, "mark");
        String edit = "/api/comments/" + sent.get("id").asLong();

        assertThat(sent.get("spoiler").asBoolean()).isTrue();
        var retry = exchange(author, "POST", path, draft, 201, "mark");
        assertThat(retry.get("id")).isEqualTo(sent.get("id"));
        assertThat(retry.get("spoiler").asBoolean()).isTrue();
        exchange(author, "POST", path, Map.of("body", "Ending", "spoiler", false), 409, "mark");
        var edited = call(author, "PATCH", edit, Map.of("body", "Edited"), 200);
        assertThat(edited.get("spoiler").asBoolean()).isTrue();
        assertThat(get(author, "/api/users/me/comments").at("/content/0/spoiler").asBoolean()).isTrue();

        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        call(viewer, "POST", path, Map.of("parentId", sent.get("id").asLong(), "body", "Answer"), 201);

        var threads = get(viewer, path);
        assertThat(threads.at("/content/0/body").asString()).isEqualTo("Edited");
        assertThat(threads.at("/content/0/spoiler").asBoolean()).isTrue();
        assertThat(threads.at("/content/0/replies/0/spoiler").asBoolean()).isTrue();
        assertThat(threads.at("/content/0/replies/0/ownSpoiler").asBoolean()).isFalse();
        assertThat(get(author, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(threads.get("total").asInt()).isEqualTo(2);
        assertThat(get(viewer, path + "/count").get("count").asInt()).isEqualTo(2);
        assertThat(get(viewer, "/api/novels/" + novel + "/comment-counts").get(Long.toString(chapter)).asInt()).isEqualTo(2);

        events.clear();
        call(author, "PATCH", edit, Map.of("body", "Edited", "spoiler", false), 200);
        assertThat(events.stream(NotificationReadEvent.class)).contains(new NotificationReadEvent(author.id()));
        assertThat(get(viewer, path).at("/content/0/spoiler").asBoolean()).isFalse();
        assertThat(get(viewer, path).at("/content/0/replies/0/spoiler").asBoolean()).isFalse();
        assertThat(get(author, INBOX).at("/items/0/excerpt").asString()).isEqualTo("Answer");
    }

    @Test
    void removingSpoilersInAnEditNeverOpensTheFormerWordsInEitherBell(@Autowired ApplicationEvents events) throws Exception {
        String path = "/api/chapters/" + chapter + "/comments";
        long root = call(viewer, "POST", path, Map.of("body", "Hello"), 201).get("id").asLong();
        var draft = Map.of("parentId", root, "body", "The secret", "spoiler", true);
        long reply = call(author, "POST", path, draft, 201).get("id").asLong();
        var notice = get(viewer, INBOX).at("/items/0");

        assertThat(notice.get("excerpt").isNull()).isTrue();
        call(author, "PATCH", "/api/comments/" + reply, Map.of("body", "Safe", "spoiler", false), 200);

        events.clear();
        call(author, "PATCH", "/api/comments/" + reply, Map.of("body", "Safe", "spoiler", false), 200);
        assertThat(events.stream(NotificationReadEvent.class)).isEmpty();

        var current = get(viewer, INBOX + "/" + notice.get("id").asString());
        assertThat(current.get("seq")).isEqualTo(notice.get("seq"));
        assertThat(current.get("excerpt").asString()).isEqualTo("Safe");
        assertThat(get(viewer, INBOX + "/alerts?after=0").at("/0/excerpt").asString()).isEqualTo("Safe");
        assertThat(get(viewer, "/api/notifications").at("/content/0/excerpt").asString()).isEqualTo("Safe");

        call(author, "PATCH", "/api/comments/" + reply, Map.of("body", "Replacement", "spoiler", true), 200);
        assertThat(get(viewer, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(viewer, "/api/notifications").at("/content/0/excerpt").isNull()).isTrue();
    }

    @Test
    void theReaderSeesTheMarkedPassageButItsAnchorNeedsAnExplicitRevealForTheExcerpt() throws Exception {
        String path = "/api/chapters/" + chapter;
        long id = passage(true);
        String anchor = "/api/passages/annotations/" + id + "/anchor";
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);

        var seen = get(viewer, path + "/passages/0/comments?hash=" + HASH).get(0);
        assertThat(seen.get("spoiler").asBoolean()).isTrue();
        assertThat(seen.get("body").asString()).isEqualTo("Ending");
        assertThat(get(viewer, path + "/activity").at("/blocks/0/commentCount").asInt()).isOne();
        call(viewer, "GET", anchor, null, 403);
        assertThat(get(viewer, anchor + "?reveal=true").get("excerpt").asString()).isEqualTo("Secret paragraph");
        assertThat(get(author, anchor).get("excerpt").asString()).isEqualTo("Secret paragraph");

        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "NEVER"), 200);
        assertThat(get(viewer, anchor).get("excerpt").isNull()).isTrue();
        assertThat(get(viewer, anchor).at("/chapterRef/title").asString()).isEmpty();
    }

    @Test
    void aPassageEditKeepsItsThreadAndRingsTheChapterAndNewMentionOnce(@Autowired ApplicationEvents events) throws Exception {
        long id = passage(true);
        String path = "/api/passages/comments/" + id;
        var reply = Map.of("parentId", id, "body", "Answer", "blockIndex", 0, "textHash", HASH);
        var sent = call(viewer, "POST", "/api/chapters/" + chapter + "/passages/comments", reply, 201);
        events.clear();

        var draft = Map.of("body", "Thanks @" + neighbor.pseudo(), "mentionedUserIds", List.of(neighbor.id()));
        var edited = call(author, "PATCH", path, draft, 200);
        assertThat(edited.get("edited").asBoolean()).isTrue();
        assertThat(edited.get("spoiler").asBoolean()).isTrue();
        assertThat(edited.at("/mentions/0/userId").asLong()).isEqualTo(neighbor.id());
        assertThat(edited.at("/replies/0/id")).isEqualTo(sent.get("id"));
        assertThat(edited.at("/replies/0/spoiler").asBoolean()).isTrue();
        assertThat(edited.at("/replies/0/ownSpoiler").asBoolean()).isFalse();
        String anchor = "/api/passages/annotations/" + sent.get("id").asLong() + "/anchor";
        assertThat(get(neighbor, anchor).get("excerpt").isNull()).isTrue();
        assertThat(get(neighbor, anchor + "?reveal=true").get("excerpt").asString()).isEqualTo("Secret paragraph");
        assertThat(events.stream(DiscussionChangedEvent.class))
                .containsExactly(new DiscussionChangedEvent(chapter, SourceKind.PASSAGE_COMMENT));

        events.clear();
        assertThat(call(author, "PATCH", path, draft, 200)).isEqualTo(edited);
        assertThat(events.stream(DiscussionChangedEvent.class)).isEmpty();
        assertThat(events.stream(NotificationReadEvent.class)).isEmpty();
        assertThat(get(neighbor, INBOX).at("/items/0/kind").asString()).isEqualTo("MENTION");

        var changed = call(viewer, "PATCH", "/api/passages/comments/" + sent.get("id").asLong(),
                Map.of("body", "Second answer", "spoiler", true), 200);
        assertThat(changed.get("edited").asBoolean()).isTrue();
        assertThat(item("PASSAGE_COMMENT", neighbor).at("/replies/0/spoiler").asBoolean()).isTrue();
        assertThat(call(author, "PATCH", path, Map.of("body", "Ending", "spoiler", false), 200)
                .get("spoiler").asBoolean()).isFalse();
    }

    @Test
    void removingTheWordsOfAPassageCommentKeepsItsGifAndDropsTheLink() throws Exception {
        var draft = Map.of("blockIndex", 0, "textHash", HASH, "body", "Hello @" + viewer.pseudo(),
                "mentionedUserIds", List.of(viewer.id()), "gifUrl", "https://klipy.com/hello.gif");
        var sent = call(author, "POST", "/api/chapters/" + chapter + "/passages/comments", draft, 201);
        String path = "/api/passages/comments/" + sent.get("id").asLong();
        assertThat(sent.get("mentions")).hasSize(1);

        var edited = call(author, "PATCH", path, Map.of("body", ""), 200);
        assertThat(edited.get("edited").asBoolean()).isTrue();
        assertThat(edited.get("mentions")).isEmpty();
        assertThat(edited.get("gifUrl")).isEqualTo(sent.get("gifUrl"));
        assertThat(item("PASSAGE_COMMENT", viewer).get("body").asString()).isEmpty();
    }

    @Test
    void onlyTheWriterCanEditALivePassageCommentAndItMustRemainReadable() throws Exception {
        long id = passage(false);
        String path = "/api/passages/comments/" + id;
        var edit = Map.of("body", "Changed");
        call(author, "PATCH", path, Map.of("body", "   "), 400);
        call(author, "PATCH", path, Map.of("body", "x".repeat(1001)), 400);
        call(viewer, "PATCH", path, edit, 404);
        call(author, "PATCH", "/api/passages/comments/" + privateQuote(chapter), edit, 404);
        call(author, "DELETE", "/api/passages/annotations/" + id, null, 204);
        call(author, "PATCH", path, edit, 404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHAPTER_COMMENT", "PASSAGE_COMMENT", "REVIEW"})
    void theTeamSeesTheEvidenceAndItsMarkSurvivesAnAuthorEditUntilUndo(String kind) throws Exception {
        Member moderator = member("Moderator", "safety@example.test");
        String reviews = "/api/novels/" + novel + "/reviews";
        String comments = "/api/chapters/" + chapter + "/comments";
        long id = switch (kind) {
            case "REVIEW" -> call(author, "PUT", reviews, Map.of("rating", 4, "body", "Ending"), 200).get("id").asLong();
            case "CHAPTER_COMMENT" -> call(author, "POST", comments, Map.of("body", "Ending"), 201).get("id").asLong();
            default -> passage(false);
        };

        call(moderator, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        call(neighbor, "POST", "/api/community/" + kind + "/" + id + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        long report = jdbc.sql("SELECT id FROM social_report WHERE reporter_id = ?").param(neighbor.id()).query(Long.class).single();
        String detail = MODERATION + "/cases/" + report;

        assertThat(get(moderator, detail).at("/summary/excerpt").asString()).isEqualTo("Ending");
        var decision = Map.of("move", "MARK_SPOILER", "reason", "SPOILER");
        long action = call(moderator, "POST", detail + "/decision", decision, 200).get("id").asLong();

        if (kind.equals("REVIEW")) {
            call(author, "PUT", reviews, Map.of("rating", 4, "body", "Revised", "spoiler", false), 200);
        } else if (kind.equals("CHAPTER_COMMENT")) {
            call(author, "PATCH", "/api/comments/" + id, Map.of("body", "Revised", "spoiler", false), 200);
        } else {
            call(author, "PATCH", "/api/passages/comments/" + id, Map.of("body", "Revised", "spoiler", false), 200);
        }

        assertThat(item(kind, viewer).get("spoiler").asBoolean()).isTrue();
        assertThat(item(kind, author).get("body").asString()).isNotBlank();
        call(moderator, "POST", MODERATION + "/actions/" + action + "/undo", null, 204);
        assertThat(item(kind, viewer).get("spoiler").asBoolean()).isFalse();
    }

    private long passage(boolean marked) throws Exception {
        var body = Map.of("body", "Ending", "blockIndex", 0, "textHash", HASH, "excerpt", "Secret paragraph", "spoiler", marked);

        return call(author, "POST", "/api/chapters/" + chapter + "/passages/comments", body, 201).get("id").asLong();
    }

    private JsonNode item(String kind, Member reader) throws Exception {
        return switch (kind) {
            case "REVIEW" -> get(reader, "/api/novels/" + novel + "/reviews").at("/content/0");
            case "CHAPTER_COMMENT" -> get(reader, "/api/chapters/" + chapter + "/comments").at("/content/0");
            default -> get(reader, "/api/chapters/" + chapter + "/passages/0/comments?hash=" + HASH).get(0);
        };
    }
}
