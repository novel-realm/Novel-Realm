package com.novelrealm.module.account.directory;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.novelrealm.module.account.directory.CommunityPolicyService.Action;

/**
 * The rules of {@link CommunityPolicyService}, {@code app.community}: the version of the terms a member accepts before
 * they share anything, and how many times they may do each action within its window. application.yml declares them all.
 */
@ConfigurationProperties(prefix = "app.community")
record CommunityProperties(int termsVersion, Map<Action, Integer> limits) {

    CommunityProperties {
        if (termsVersion < 1 || Stream.of(Action.values()).anyMatch(action -> limits.getOrDefault(action, 0) < 1)) {
            throw new IllegalArgumentException("Invalid community policy");
        }
    }

    int limit(Action action) {
        return Objects.requireNonNull(limits.get(action));
    }
}
