package com.novelrealm.module.account.directory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;

import com.novelrealm.module.account.directory.CommunityPolicyService.Action;

/** What application.yml declares, and what the environment of the container changes. */
class CommunityPropertiesTest {

    @Test
    void theFileDeclaresTheVersionOfTheRulesAndTheLimitOfEveryAction() throws IOException {
        var settings = bind(Map.of());

        assertThat(settings.termsVersion()).isOne();
        assertThat(settings.limits()).isEqualTo(Map.of(Action.COMMENT, 120, Action.POST, 60, Action.IMAGE, 500,
                Action.MESSAGE, 300, Action.REQUEST, 100, Action.REACTION, 600, Action.FOLLOW, 240, Action.REPORT, 120,
                Action.REVIEW, 60, Action.PROFILE, 60));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APP_COMMUNITY_TERMSVERSION", "APP_COMMUNITY_TERMS_VERSION"})
    void theEnvironmentChangesOneValueAndLeavesTheOthers(String version) throws IOException {
        var settings = bind(Map.of(version, "2", "APP_COMMUNITY_LIMITS_COMMENT", "5"));

        assertThat(settings.termsVersion()).isEqualTo(2);
        assertThat(settings.limit(Action.COMMENT)).isEqualTo(5);
        assertThat(settings.limit(Action.POST)).isEqualTo(60);
    }

    @ParameterizedTest
    @ValueSource(strings = {"APP_COMMUNITY_TERMSVERSION", "APP_COMMUNITY_LIMITS_MESSAGE"})
    void aValueBelowOneStopsTheStart(String setting) {
        assertThatThrownBy(() -> bind(Map.of(setting, "0"))).isInstanceOf(BindException.class);
    }

    private static CommunityProperties bind(Map<String, Object> variables) throws IOException {
        var sources = new MutablePropertySources();
        sources.addLast(new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
        var files = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        files.forEach(sources::addLast);

        return new Binder(ConfigurationPropertySources.from(sources)).bind("app.community", CommunityProperties.class).get();
    }
}
