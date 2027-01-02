package com.novelrealm.module.catalog.extension;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceKeyValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {"chikari", "archiveofourown-fr", "69shu", "abcdefghijklmnopqrstuvwxyz-12345"})
    void aKeyOfTheIndexNamesASource(String key) {
        assertThat(SourceKeyValidator.isSourceKey(key)).isTrue();
        assertThat(SourceKeyValidator.isOfRepository(key)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"lnreader:royalroad", "my.repo_1~x-y:FWK.US", "raw.example~plugins:a%20b", "a:1"})
    void aFixedNameOfARepositoryNamesASource(String name) {
        assertThat(SourceKeyValidator.isSourceKey(name)).isTrue();
        assertThat(SourceKeyValidator.isOfRepository(name)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Chikari", "royal road", "royal.road", "abcdefghijklmnopqrstuvwxyz-123456",
        "lnreader:royal road", "lnreader:royal:road", "LNReader:royalroad", "lnreader:", ":royalroad",
        "lnreader:royal/road", "lnreader:royal|road", "lnreader:royalroad\n", "lnreader:l\u00e9gende"})
    void anotherFormNamesNone(String name) {
        assertThat(SourceKeyValidator.isSourceKey(name)).isFalse();
    }

    @Test
    void aNameLongerThanTheRowsHoldOrMissingNamesNone() {
        String longest = "lnreader:" + "a".repeat(SourceKeyValidator.MAX_LENGTH - "lnreader:".length());

        assertThat(SourceKeyValidator.isSourceKey(longest)).isTrue();
        assertThat(SourceKeyValidator.isSourceKey(longest + "a")).isFalse();
        assertThat(SourceKeyValidator.isSourceKey(null)).isFalse();
    }
}
