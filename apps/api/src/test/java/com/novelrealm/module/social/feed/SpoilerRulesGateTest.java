package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

class SpoilerRulesGateTest extends SocialFeedControllerFixtureTest {

    enum Reading { UNKNOWN, SAVED, BOOKMARK, STARTED, REACHED, BEYOND, AUTHOR }
    enum Link { NONE, NOVEL, REVIEW, CHAPTER, DISCUSSION }
    enum Result { OPEN, MARKED, REFUSED }

    /** Each row gives the result without a mark, then with a mark. */
    @ParameterizedTest
    @CsvSource(textBlock = """
            UNKNOWN,  READING, NONE,       OPEN/MARKED
            SAVED,    ALWAYS,  NOVEL,      OPEN/MARKED
            STARTED,  ALWAYS,  REVIEW,     OPEN/MARKED
            UNKNOWN,  READING, CHAPTER,    OPEN/MARKED
            UNKNOWN,  ALWAYS,  CHAPTER,    REFUSED/REFUSED
            UNKNOWN,  NEVER,   CHAPTER,    OPEN/MARKED
            BOOKMARK, READING, CHAPTER,    OPEN/MARKED
            SAVED,    READING, CHAPTER,    REFUSED/REFUSED
            SAVED,    ALWAYS,  CHAPTER,    REFUSED/REFUSED
            SAVED,    NEVER,   CHAPTER,    OPEN/MARKED
            STARTED,  READING, CHAPTER,    REFUSED/REFUSED
            STARTED,  ALWAYS,  CHAPTER,    REFUSED/REFUSED
            STARTED,  NEVER,   CHAPTER,    OPEN/MARKED
            REACHED,  READING, CHAPTER,    OPEN/MARKED
            REACHED,  ALWAYS,  CHAPTER,    OPEN/MARKED
            BEYOND,   ALWAYS,  CHAPTER,    OPEN/MARKED
            BEYOND,   NEVER,   CHAPTER,    OPEN/MARKED
            AUTHOR,   ALWAYS,  CHAPTER,    OPEN/OPEN
            AUTHOR,   READING, REVIEW,     OPEN/OPEN
            SAVED,    ALWAYS,  DISCUSSION, OPEN/MARKED
            AUTHOR,   ALWAYS,  DISCUSSION, OPEN/OPEN
            """)
    void theGateAndTheVisibleMessageAgree(Reading state, String mode, Link link, String results) throws Exception {
        long target = chapter(2);
        Member reader = prepareReader(state, mode, target);
        String[] expected = results.split("/", 2);

        for (boolean marked : new boolean[] {false, true}) {
            var result = Result.valueOf(expected[marked ? 1 : 0]);

            if (link == Link.DISCUSSION) {
                checkDiscussion(reader, target, marked, result);
            } else {
                var post = post(link, target, marked);
                var open = jdbc.sql("SELECT spoiler_open(?, author_id, chapter_id) FROM social_post WHERE id = ?")
                        .params(reader.id(), post).query(Boolean.class).single();
                var seen = get(reader, POSTS + "/" + post);

                assertThat(open).isEqualTo(result != Result.REFUSED);
                assertThat(seen.get("spoilerHidden").asBoolean()).isEqualTo(!open);
                assertThat(seen.get("spoiler").asBoolean()).isEqualTo(marked);
                assertThat(seen.get("content").isNull()).isEqualTo(!open);
                assertThat(seen.get("spoiler").asBoolean() && !seen.get("mine").asBoolean() && open)
                        .isEqualTo(result == Result.MARKED);
            }
        }
    }

    private Member prepareReader(Reading state, String mode, long target) throws Exception {
        var rows = new MemberRows(jdbc);
        Member reader = state == Reading.AUTHOR ? author : viewer;
        call(reader, "PATCH", PREFERENCES, Map.of("spoilers", mode), 200);

        switch (state) {
            case SAVED -> rows.library(reader.id(), rows.edition(novel));
            case BOOKMARK -> rows.bookmark(reader.id(), chapter);
            case STARTED -> rows.read(reader.id(), chapter);
            case REACHED -> rows.read(reader.id(), target);
            case BEYOND -> rows.read(reader.id(), chapter(3));
            case UNKNOWN, AUTHOR -> { }
        }

        return reader;
    }

    private long post(Link link, long target, boolean marked) throws Exception {
        var draft = switch (link) {
            case NONE -> Map.of("text", "Bare", "spoiler", marked);
            case NOVEL -> Map.of("novelId", novel, "text", "About the book", "spoiler", marked);
            case CHAPTER -> Map.of("novelId", novel, "chapterId", target, "text", "Ending", "spoiler", marked);
            case REVIEW -> {
                String path = "/api/novels/" + novel + "/reviews";

                if (marked) {
                    call(author, "DELETE", path + "/me", null, 204);
                }

                var review = call(author, "PUT", path, Map.of("body", "Ending", "rating", 5, "spoiler", marked), 200);
                yield Map.of("reviewId", review.get("id").asLong());
            }
            case DISCUSSION -> throw new IllegalArgumentException();
        };

        return publish(author, "example-" + marked, draft, 201).get("id").asLong();
    }

    private void checkDiscussion(Member reader, long target, boolean marked, Result result) throws Exception {
        String path = "/api/chapters/" + target + "/comments";
        var message = call(author, "POST", path, Map.of("body", "Discussion", "spoiler", marked), 201);
        var seen = get(reader, path).at("/content/0");

        assertThat(seen.get("id")).isEqualTo(message.get("id"));
        assertThat(seen.get("body").asString()).isEqualTo("Discussion");
        assertThat(seen.get("spoiler").asBoolean()).isEqualTo(marked);
        assertThat(marked && !seen.get("mine").asBoolean()).isEqualTo(result == Result.MARKED);
    }

    @ParameterizedTest
    @CsvSource({"READING, true", "NEVER, true", "ALWAYS, false"})
    void aSharedChapterMissingFromTheCatalogueFollowsTheSettingForAnUnknownBook(String mode, boolean open) throws Exception {
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", mode), 200);

        assertThat(jdbc.sql("SELECT spoiler_open(?, ?, -1)").params(viewer.id(), author.id())
                .query(Boolean.class).single()).isEqualTo(open);
    }

    @Test
    void savingAnotherEditionProtectsThisOneUntilTheLastCopyLeavesTheLibrary() throws Exception {
        long edition = jdbc.sql("""
                INSERT INTO novel_editions(novel_id, source, address, language)
                VALUES (?, 'other', ?, 'en') RETURNING id
                """).params(novel, "other-" + novel).query(Long.class).single();
        var rows = new MemberRows(jdbc);
        rows.library(viewer.id(), edition);
        var draft = Map.of("quoteId", privateQuote(chapter), "spoiler", true);
        long id = publish(author, "saved", draft, 201).get("id").asLong();
        call(author, "PUT", "/api/me/pinned-post", Map.of("postId", id), 200);
        call(viewer, "PUT", author.follow(), null, 200);

        JsonNode hidden = get(viewer, POSTS + "/" + id);
        assertThat(hidden.get("content").isNull()).isTrue();
        assertThat(get(viewer, COMMUNITY).at("/items/0")).isEqualTo(hidden);
        assertThat(get(viewer, "/api/social/feed?scope=following").at("/items/0")).isEqualTo(hidden);
        assertThat(get(viewer, "/api/members/" + author.id() + "/posts").at("/items/0")).isEqualTo(hidden);
        assertThat(get(viewer, author.profile()).get("pinnedPostId").asLong()).isEqualTo(id);

        rows.library(viewer.id(), edition, null, 0);
        assertThat(get(viewer, POSTS + "/" + id).at("/content/quotedText").asString()).isEqualTo("Secret passage");
    }
}
