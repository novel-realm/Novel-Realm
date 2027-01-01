package com.novelrealm.module.catalog.sheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.catalog.edition.EditionChapterService;
import com.novelrealm.module.catalog.edition.EditionService;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.UnknownSourceException;
import com.novelrealm.module.catalog.merge.WorkMergeLogService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.sheet.SheetLookupRequest.SheetAddressRequest;
import com.novelrealm.module.catalog.sheet.SheetReportRequest.SheetChapterRequest;
import com.novelrealm.module.catalog.sheet.SheetReportResponse.ReportedChapterResponse;

/** The sheets of the sources of the repositories, which the index of the extensions does not list. */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, SheetService.class, SheetValidator.class, SheetEditionService.class,
        SheetChapterService.class, EditionService.class, EditionChapterService.class, WorkMergeLogService.class,
        NovelCatalogService.class})
class SheetServiceRepositoryTest {

    private static final String SOURCE = "lnreader:royalroad";
    private static final String PAGE = "https://example.org/book?id=4";

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private SheetService sheets;

    @MockitoBean
    private UserDirectoryService directory;

    @MockitoBean
    private AttemptThrottleService throttle;

    @MockitoBean
    private ExtensionIndexService extensionIndex;

    private String alice = "";
    private String bruno = "";

    @BeforeEach
    void signIn() {
        when(extensionIndex.requireSite(anyString())).thenThrow(new UnknownSourceException());
        alice = member("alice");
        bruno = member("bruno");
    }

    @Test
    void theReportsOfOnePageByTwoMembersJoinOneEdition() {
        SheetReportResponse first = sheets.report(alice, report(SOURCE, PAGE, null, "1", "novel/2"));

        SheetReportResponse second = sheets.report(bruno, report(SOURCE, PAGE, null, "novel/2", PAGE + "&c=3"));

        assertThat(first.created()).isTrue();
        assertThat(second.created()).isFalse();
        assertThat(second.editionId()).isEqualTo(first.editionId());
        assertThat(second.added()).isEqualTo(1);
        assertThat(second.chapters()).extracting(ReportedChapterResponse::address)
                .containsExactly("novel/2", PAGE + "&c=3");
        assertThat(jdbc.sql("SELECT source || ' ' || address || ' ' || language FROM novel_editions WHERE id = ?")
                .param(first.editionId()).query(String.class).single()).isEqualTo(SOURCE + " " + PAGE + " all");
    }

    @Test
    void theSameAddressAtTwoSourcesIsTwoWorks() {
        SheetReportResponse one = sheets.report(alice, report(SOURCE, "123", null));

        SheetReportResponse other = sheets.report(alice, report("elsewhere:royalroad", "123", null));

        assertThat(other.created()).isTrue();
        assertThat(other.novelId()).isNotEqualTo(one.novelId());
    }

    @Test
    void theLongestNameAndAddressAreStoredAndLookedUpAsTheyWereReported() {
        String name = "lnreader:" + "a".repeat(191);
        String address = "\uD83D\uDCD6".repeat(256);
        SheetReportResponse reported = sheets.report(alice, report(name, address, null, address));

        List<SheetLookupResponse> known = sheets.lookup(new SheetLookupRequest(List.of(
                new SheetAddressRequest(name, address), new SheetAddressRequest(name, address + " "),
                new SheetAddressRequest("not a name:x", address))));

        assertThat(known).containsExactly(new SheetLookupResponse(name, address, reported.novelId(),
                reported.editionId(), 0, 0, 0));
    }

    @Test
    void aMigrationToARepositoryAndBackKeepsTheWorkOfTheNovel() {
        doReturn(new ExtensionSiteResponse("royalroad", "royalroad", "all", Set.of("www.royalroad.example")))
                .when(extensionIndex).requireSite("royalroad");
        SheetReportResponse site = sheets.report(alice, report("royalroad", "/fiction/4", null));

        SheetReportResponse moved = sheets.report(alice, report(SOURCE, "fiction/4", site.novelId()));
        SheetReportResponse back = sheets.report(alice, report("royalroad", "/fiction/4", moved.novelId()));

        assertThat(moved.created()).isTrue();
        assertThat(moved.novelId()).isEqualTo(site.novelId());
        assertThat(back.created()).isFalse();
        assertThat(back.editionId()).isEqualTo(site.editionId());
    }

    @Test
    void aKeyTheIndexDoesNotListIsStillRefused() {
        assertThatThrownBy(() -> sheets.report(alice, report("royalroad", "/fiction/4", null)))
                .isInstanceOf(UnknownSourceException.class);
    }

    private static SheetReportRequest report(String source, String address, @Nullable Long joined, String... chapters) {
        return new SheetReportRequest(source, address, "all", "Saga", null, null, joined, Stream.of(chapters)
                .map(chapter -> new SheetChapterRequest(chapter, "One", null, null)).toList());
    }

    /** A member, signed in under the email this answers. */
    private String member(String pseudo) {
        String email = pseudo + "@example.com";
        when(directory.requireIdByEmail(email)).thenReturn(SheetServiceTest.member(entities, pseudo));

        return email;
    }
}
