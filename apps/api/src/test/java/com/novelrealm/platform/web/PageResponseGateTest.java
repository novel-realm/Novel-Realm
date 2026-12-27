package com.novelrealm.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

class PageResponseGateTest extends SocialFeedControllerFixtureTest {

    @ParameterizedTest
    @ValueSource(strings = {"/chapters/{chapter}/comments", "/me/quotes", "/users/me/comments", "/notifications",
            "/novels/{novel}/reviews"})
    void aPageBeyondTheIntegerRowLimitReturnsAParameterError(String route) throws Exception {
        String path = "/api" + route.replace("{chapter}", Long.toString(chapter)).replace("{novel}", Long.toString(novel));
        var error = call(viewer, "GET", path + "?page=2147483647&size=50", null, 400);

        assertThat(error.get("code").asString()).isEqualTo("INVALID_PARAMETER");
        assertThat(error.at("/args/name").asString()).isEqualTo("page");
    }
}
