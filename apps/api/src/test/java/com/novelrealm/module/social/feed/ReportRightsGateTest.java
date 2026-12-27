package com.novelrealm.module.social.feed;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Who may report what, for each kind of content and each relation between its author and the reader, a moderator being a
 * reader like another. A mute limits nothing; a block closes what its two members published to one another.
 */
class ReportRightsGateTest extends SocialFeedControllerFixtureTest {

    enum Relation { NONE, READER_BLOCKS, AUTHOR_BLOCKS, READER_MUTES, AUTHOR_MUTES, AUTHOR_GONE }

    private static final Map<String, String> REASON = Map.of("reasonCode", "HARASSMENT");

    @ParameterizedTest
    @CsvSource({
            // relation, the member, what they published, what they sent in private
            "NONE, 204, 204, 204",
            "READER_BLOCKS, 204, 404, 404",
            "AUTHOR_BLOCKS, 204, 404, 204",
            "READER_MUTES, 204, 204, 204",
            "AUTHOR_MUTES, 204, 204, 204",
            "AUTHOR_GONE, 404, 204, 204"})
    void everyKindOfContentFollowsTheSameRule(Relation relation, int profile, int published, int sent) throws Exception {
        Map<Member, List<String>> chats = new LinkedHashMap<>();

        for (Member reader : List.of(viewer, member("Moderator", "safety@example.test"))) chats.put(reader, messages(reader));

        List<String> publications = publications(author);

        for (Member reader : chats.keySet()) impose(relation, reader);

        if (relation == Relation.AUTHOR_GONE) call(author, "DELETE", "/api/users/me", null, 204);

        for (var chat : chats.entrySet()) {
            Member reader = chat.getKey();
            call(reader, "POST", "/api/members/" + author.id() + "/reports", REASON, profile);

            for (String report : publications) call(reader, "POST", report, REASON, published);

            for (String report : chat.getValue()) call(reader, "POST", report, REASON, sent);
        }
    }

    @Test
    void nobodyReportsThemselves() throws Exception {
        call(author, "POST", "/api/members/" + author.id() + "/reports", REASON, 400);

        for (String report : publications(author)) call(author, "POST", report, REASON, 400);
    }

    private List<String> publications(Member member) throws Exception {
        long post = publish(member, "own", recap("A post"), 201).get("id").asLong();
        long host = publish(neighbor, "host", recap("Read together"), 201).get("id").asLong();
        long reply = call(member, "POST", POSTS + "/" + host + "/replies", Map.of("body", "A reply"), 201).get("id").asLong();
        String discussion = "/api/chapters/" + chapter;
        long comment = call(member, "POST", discussion + "/comments", Map.of("body", "A comment"), 201).get("id").asLong();
        long passage = call(member, "POST", discussion + "/passages/comments",
                Map.of("blockIndex", 0, "textHash", "0123456789abcdef", "body", "On a passage"), 201).get("id").asLong();
        long review = call(member, "PUT", "/api/novels/" + novel + "/reviews", Map.of("rating", 2), 200).get("id").asLong();

        return List.of(
                POSTS + "/" + post + "/reports",
                POSTS + "/" + host + "/replies/" + reply + "/reports",
                "/api/community/POST_COMMENT/" + reply + "/reports",
                "/api/community/CHAPTER_COMMENT/" + comment + "/reports",
                "/api/community/PASSAGE_COMMENT/" + passage + "/reports",
                "/api/community/REVIEW/" + review + "/reports");
    }

    private List<String> messages(Member reader) throws Exception {
        String chats = "/api/messaging/conversations";
        String chat = chats + "/" + call(author, "POST", chats, Map.of("memberId", reader.id()), 200).get("id").asLong();
        long message = call(author, "POST", chat + "/messages",
                Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "A message"), 201).get("id").asLong();

        return List.of(chat + "/messages/" + message + "/reports", chat + "/reports");
    }

    private void impose(Relation relation, Member reader) throws Exception {
        switch (relation) {
            case READER_BLOCKS -> call(reader, "PUT", "/api/me/blocks/" + author.id(), null, 204);
            case AUTHOR_BLOCKS -> call(author, "PUT", "/api/me/blocks/" + reader.id(), null, 204);
            case READER_MUTES -> call(reader, "PUT", "/api/me/mutes/" + author.id(), null, 204);
            case AUTHOR_MUTES -> call(author, "PUT", "/api/me/mutes/" + reader.id(), null, 204);
            case AUTHOR_GONE, NONE -> { }
        }
    }
}
