package com.novelrealm.module.discussion.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

class CommentContentGateTest extends SocialFeedControllerFixtureTest {

    private static final String SPACES = "\u00a0 \u202f";
    private static final String GIF = "https://klipy.com/hello.gif";

    @ParameterizedTest
    @EnumSource(SourceKind.class)
    void spacesAloneNeedAGif(SourceKind kind) throws Exception {
        String path = createPath(kind);
        var empty = call(author, "POST", path, draft(kind, SPACES), 400);

        assertThat(empty.get("code").asString()).isEqualTo("MESSAGE_EMPTY");
        var withGif = new HashMap<>(draft(kind, SPACES));
        withGif.put("gifUrl", GIF);

        var posted = call(author, "POST", path, withGif, 201);
        assertThat(posted.get("body").asString()).isEmpty();
        assertThat(posted.get("gifUrl").asString()).isEqualTo(GIF);
    }

    @ParameterizedTest
    @EnumSource(SourceKind.class)
    void spacesCannotReplaceTheLastWordsOfAComment(SourceKind kind) throws Exception {
        var posted = call(author, "POST", createPath(kind), draft(kind, "Still here"), 201);
        String path = switch (kind) {
            case CHAPTER_COMMENT -> "/api/comments/";
            case PASSAGE_COMMENT -> "/api/passages/comments/";
            case POST_COMMENT -> "/api/social/comments/";
        };

        var empty = call(author, "PATCH", path + posted.get("id").asLong(), Map.of("body", SPACES), 400);
        assertThat(empty.get("code").asString()).isEqualTo("MESSAGE_EMPTY");
    }

    private String createPath(SourceKind kind) throws Exception {
        return switch (kind) {
            case CHAPTER_COMMENT -> "/api/chapters/" + chapter + "/comments";
            case PASSAGE_COMMENT -> "/api/chapters/" + chapter + "/passages/comments";
            case POST_COMMENT -> POSTS + "/" + publish(author, "post", Map.of("text", "Hello"), 201).get("id").asLong() + "/comments";
        };
    }

    private static Map<String, Object> draft(SourceKind kind, String body) {
        return kind == SourceKind.PASSAGE_COMMENT
                ? Map.of("body", body, "blockIndex", 0, "textHash", BlockHashes.of("First"))
                : Map.of("body", body);
    }
}
