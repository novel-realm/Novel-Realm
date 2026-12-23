package com.novelrealm.module.sync.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/** The settings the server takes are the ones the app syncs, decision D10, and those an older app still sends. */
class SyncedPreferencesGateTest {

    private static final Path APP_KEYS = Path.of("../mobile/app/src/main/java/com/novelrealm/mobile/core/preference/"
            + "synced/SyncedPreferenceKey.kt");
    private static final Pattern ENTRY = Pattern.compile("^\\s+[A-Z_]+\\(\"([^\"]+)\", Kind\\.", Pattern.MULTILINE);

    @Test
    void theServerTakesExactlyTheKeysTheAppSyncs() throws IOException {
        Matcher entries = ENTRY.matcher(Files.readString(APP_KEYS));
        Set<String> appKeys = entries.results().map(entry -> entry.group(1)).collect(Collectors.toSet());

        assertThat(appKeys).hasSizeGreaterThan(10);
        assertThat(SyncSettingValidator.SYNCED_PREFERENCES).isEqualTo(appKeys);
        assertThat(SyncSettingValidator.RETIRED_PREFERENCES).doesNotContainAnyElementsOf(appKeys);
    }
}
