package com.novelrealm;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import jakarta.validation.constraints.Size;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.novelrealm.module.catalog.sheet.SheetReportRequest;
import com.novelrealm.module.catalog.sheet.SheetReportRequest.SheetChapterRequest;

/**
 * The limits the app keeps within before it sends are those the server refuses past: one lowered on a single side would
 * have whole batches, sheets or novels refused.
 */
class AppLimitsGateTest {

    private static final Path APP = Path.of("../mobile/app/src/main/java");
    private static final Path SERVER = Path.of("src/main/java");
    private static final long MEGABYTE = 1024L * 1024L;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            SyncCollector.kt    | NOVELS                   | SyncRequest.java          | MAX_NOVELS
            SyncCollector.kt    | CHAPTERS                 | SyncRequest.java          | MAX_CHAPTERS
            SyncCollector.kt    | CATEGORIES               | SyncRequest.java          | MAX_CATEGORIES
            SyncCollector.kt    | CLEARS                   | SyncRequest.java          | MAX_HISTORY_CLEARS
            SyncCollector.kt    | PREFERENCES              | SyncRequest.java          | MAX_PREFERENCES
            UpdateNovelNotes.kt | MAX_NOTES_LENGTH         | SyncValidator.java        | NOTES_LENGTH
            CategoryDialogs.kt  | MAX_CATEGORY_NAME_LENGTH | SyncSettingValidator.java | CATEGORY_NAME_LENGTH
            CustomCovers.kt     | MAX_COVER_PIXELS         | ImageUploadValidator.java | MAXIMUM_PIXELS
            SheetRequests.kt    | ADDRESS                  | SiteAddressValidator.java | MAX_LENGTH
            SheetRequests.kt    | CHAPTERS_PER_EDITION     | SheetChapterService.java  | MAX_CHAPTERS_PER_EDITION
            """)
    void theAppKeepsWithinTheLimitOfTheServer(String appFile, String appName, String serverFile, String serverName)
            throws IOException {
        assertThat(constant(APP, appFile, appName)).isEqualTo(constant(SERVER, serverFile, serverName));
    }

    @Test
    void theAppShrinksACustomCoverToTheWeightTheServerTakes() throws IOException {
        assertThat(constant(APP, "CustomCovers.kt", "MAX_COVER_BYTES"))
                .isEqualTo(constant(SERVER, "SyncCoverService.java", "MAX_MEGABYTES") * MEGABYTE);
    }

    @ParameterizedTest
    @CsvSource({"TITLE, title", "AUTHOR, author", "COVER, coverUrl", "CHAPTERS_PER_CALL, chapters",
            "CHAPTER_NAME, name"})
    void theAppCutsASheetToTheSizesItsReportTakes(String appName, String field) throws IOException {
        long accepted = Stream.of(SheetReportRequest.class, SheetChapterRequest.class)
                .flatMap(type -> Stream.of(type.getDeclaredMethods()))
                .filter(accessor -> accessor.getName().equals(field))
                .map(accessor -> accessor.getAnnotation(Size.class).max())
                .findFirst().orElseThrow();

        assertThat(constant(APP, "SheetRequests.kt", appName)).isEqualTo(accepted);
    }

    /** The value of the constant a source file of the tree declares, a number or a product of numbers. */
    private static long constant(Path tree, String file, String name) throws IOException {
        try (Stream<Path> sources = Files.walk(tree)) {
            Path source = sources.filter(path -> path.endsWith(file)).findFirst().orElseThrow();
            Matcher declared = Pattern.compile("\\b" + name + " = ([0-9_ *]+)L?;?$", Pattern.MULTILINE)
                    .matcher(Files.readString(source));

            assertThat(declared.find()).as("%s of %s", name, file).isTrue();

            return Stream.of(declared.group(1).replace("_", "").split("\\*"))
                    .mapToLong(factor -> Long.parseLong(factor.strip())).reduce(1, (left, right) -> left * right);
        }
    }
}
