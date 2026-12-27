package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SocialFeedControllerAlertsIntegrationTest extends SocialFeedControllerFixtureTest {

    @Test
    void onlyTheViewerSeesTheirChoiceAndFollowingAgainStartsOver() throws Exception {
        assertThat(get(viewer, author.profile()).at("/member/alerts").isNull()).isTrue();
        var followed = call(viewer, "PUT", author.follow(), null, 200);
        assertThat(followed.get("alerts").asString()).isEqualTo("POSTS");

        var changed = call(viewer, "PATCH", author.follow(), Map.of("alerts", "OFF"), 200);
        assertThat(changed.get("relation").asString()).isEqualTo("FOLLOWING");
        assertThat(changed.get("alerts").asString()).isEqualTo("OFF");
        assertThat(call(viewer, "PUT", author.follow(), null, 200)).isEqualTo(changed);
        assertThat(get(viewer, author.profile()).at("/member/alerts").asString()).isEqualTo("OFF");
        String following = "/api/members/" + viewer.id() + "/following";
        assertThat(get(viewer, following).at("/items/0/alerts").asString()).isEqualTo("OFF");
        assertThat(get(neighbor, following).at("/items/0/alerts").isNull()).isTrue();
        assertThat(get(viewer, "/api/members/search?q=" + author.pseudo()).at("/items/0/alerts").asString()).isEqualTo("OFF");

        call(viewer, "DELETE", author.follow(), null, 204);

        assertThat(call(viewer, "PUT", author.follow(), null, 200).get("alerts").asString()).isEqualTo("POSTS");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRequestHasNoBellUntilAccepted(boolean manually) throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        var patch = Map.of("alerts", "POSTS_AND_REPLIES");
        call(viewer, "PATCH", author.follow(), patch, 404);
        assertThat(call(viewer, "PUT", author.follow(), null, 200).get("alerts").isNull()).isTrue();
        assertThat(get(viewer, author.profile()).at("/member/alerts").isNull()).isTrue();
        call(viewer, "PATCH", author.follow(), patch, 404);

        if (manually) {
            call(author, "PUT", viewer.accept(), null, 204);
        } else {
            call(author, "PATCH", PREFERENCES, Map.of("privateProfile", false), 200);
        }

        assertThat(get(viewer, author.profile()).at("/member/alerts").asString()).isEqualTo("POSTS");
        assertThat(call(viewer, "PATCH", author.follow(), patch, 200).get("alerts").asString()).isEqualTo("POSTS_AND_REPLIES");
    }

    @Test
    void anInvalidLevelCannotChangeAFollow() throws Exception {
        call(viewer, "PUT", author.follow(), null, 200);
        call(viewer, "PATCH", author.follow(), Map.of(), 400);
        call(viewer, "PATCH", author.follow(), Map.of("alerts", "EVERYTHING"), 400);

        assertThat(get(viewer, author.profile()).at("/member/alerts").asString()).isEqualTo("POSTS");
    }
}
