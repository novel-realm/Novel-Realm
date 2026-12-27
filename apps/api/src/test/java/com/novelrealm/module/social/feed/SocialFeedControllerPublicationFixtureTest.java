package com.novelrealm.module.social.feed;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

public abstract class SocialFeedControllerPublicationFixtureTest extends SocialFeedControllerFixtureTest {

    @Autowired @Qualifier("publicationExecutor") private Executor publications;

    protected void subscribe(Member follower, String level) throws Exception {
        call(follower, "PUT", author.follow(), null, 200);
        call(follower, "PATCH", author.follow(), Map.of("alerts", level), 200);
    }

    protected AutoCloseable pauseDelivery() {
        var release = new CompletableFuture<Void>();
        publications.execute(release::join);

        return () -> release.complete(null);
    }

    protected void complete() throws Exception {
        CompletableFuture.runAsync(() -> {}, publications).get(10, TimeUnit.SECONDS);
    }
}
