package com.novelrealm.module.social.publication;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

class SocialPublicationServiceIntegrationTest extends SocialFeedControllerFixtureTest {

    private static final String URL = "https://media.klipy.com/wave.gif";
    private static final String STILL = "https://klipy.com/wave.jpg";

    @Test
    void retriesFromAnInstalledAppKeepTheirFingerprint() throws Exception {
        var draft = Map.of("text", "Hello", "spoiler", false);
        var sent = publish(author, "classic", draft, 201);
        var fingerprint = jdbc.sql("SELECT fingerprint FROM social_post_receipt WHERE post_id = ?")
                .param(sent.get("id").asLong()).query(String.class).single();

        assertThat(fingerprint).isEqualTo("174b515c44a24ba32f1a657dde000b4318e259a984b0e5ed5aa51c5402175c28");
        assertThat(publish(author, "classic", draft, 201)).isEqualTo(sent);
        publish(author, "classic", Map.of("text", "Hello", "spoiler", false, "gifUrl", URL), 409);
        publish(author, "classic", Map.of("text", "Hello", "spoiler", false, "mentionedUserIds", List.of(viewer.id())), 409);
    }

    @Test
    void aGifCanStandAloneInTheFeedProfileAndPost() throws Exception {
        var draft = Map.of("gifUrl", URL, "gifPreviewUrl", STILL, "gifId", "wave", "gifWidth", 480, "gifHeight", 320);
        var sent = publish(author, "gif", draft, 201);
        var gif = sent.at("/content/gif");
        String path = POSTS + "/" + sent.get("id").asLong();

        assertThat(sent.get("kind").asString()).isEqualTo("NOTE");
        assertThat(gif.get("url").asString()).isEqualTo(URL);
        assertThat(gif.get("previewUrl").asString()).isEqualTo(STILL);
        assertThat(gif.get("id").asString()).isEqualTo("wave");
        assertThat(gif.get("width").asInt()).isEqualTo(480);
        assertThat(gif.get("height").asInt()).isEqualTo(320);
        var first = get(viewer, COMMUNITY).at("/items/0/content");
        assertThat(first.get("gif")).isEqualTo(gif);
        assertThat(first.get("media")).hasSize(1);
        assertThat(first.at("/media/0/url").asString()).isEqualTo(STILL);
        assertThat(first.at("/media/0/width").asInt()).isEqualTo(480);
        assertThat(first.at("/media/0/height").asInt()).isEqualTo(320);
        assertThat(get(viewer, "/api/members/" + author.id() + "/posts").at("/items/0/content/gif")).isEqualTo(gif);
        assertThat(get(viewer, path).at("/content/gif")).isEqualTo(gif);
        assertThat(publish(author, "gif", draft, 201)).isEqualTo(sent);
    }

    @Test
    void aGifReservesItsPlaceBehindTheChapterGateWithoutGivingAwayTheImage() throws Exception {
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        var draft = Map.of("chapterId", chapter, "gifUrl", URL, "gifWidth", 480, "gifHeight", 320);
        long id = publish(author, "gif", draft, 201).get("id").asLong();
        var closed = get(viewer, POSTS + "/" + id);

        assertThat(closed.get("content").isNull()).isTrue();
        assertThat(closed.toString()).doesNotContain("klipy");
        assertThat(closed.at("/veil/shape").asString()).isEqualTo("IMAGES");
        assertThat(closed.at("/veil/ratio").floatValue()).isEqualTo(1.5f);

        var open = call(viewer, "POST", POSTS + "/" + id + "/reveal", null, 200);
        assertThat(open.at("/content/gif/previewUrl").asString()).isEqualTo(URL);
        assertThat(open.at("/content/gif/id").asString()).startsWith("url-");
        assertThat(open.at("/content/media/0/url").asString()).isEqualTo(URL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://klipy.com/a", "https://klipy.com.evil.example/a", "not a url"})
    void bothGifUrlsMustComeFromThePicker(String url) throws Exception {
        publish(author, "bad", Map.of("text", "Hi", "gifUrl", url), 400);
        publish(author, "bad", Map.of("gifUrl", URL, "gifPreviewUrl", url), 400);
    }

    @Test
    void aGifHasTheSameLimitsAsInACommentAndTakesTheOnlyAttachmentSlot() throws Exception {
        publish(author, "bad", Map.of("gifUrl", URL, "gifId", "a".repeat(101)), 400);
        publish(author, "bad", Map.of("gifUrl", URL, "gifHeight", -1), 400);
        publish(author, "bad", Map.of("gifUrl", URL, "gifWidth", -1), 400);
        publish(author, "bad", Map.of("gifUrl", URL + "a".repeat(500)), 400);
        publish(author, "bad", Map.of("gifUrl", URL, "gifPreviewUrl", STILL + "a".repeat(500)), 400);

        for (var other : List.of(Map.of("gifUrl", URL, "quoteId", 1), Map.of("gifUrl", URL, "reviewId", 1),
                Map.of("gifUrl", URL, "media", List.of(Map.of("id", 1))))) {
            assertThat(publish(author, "bad", other, 400).get("code").asString()).isEqualTo("POST_SINGLE_ATTACHMENT");
        }
    }
}
