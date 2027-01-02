package com.novelrealm.module.catalog.sheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.catalog.edition.EditionService.SourcePage;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.UnknownSourceException;
import com.novelrealm.module.catalog.sheet.SheetReportRequest.SheetChapterRequest;
import com.novelrealm.platform.web.ApiException;

class SheetValidatorTest {

    private static final ExtensionSiteResponse ROMANS =
            new ExtensionSiteResponse("romans", "romans", "fr", Set.of("www.romans.example", "romans-miroir.example"));

    private final ExtensionIndexService extensionIndex = mock(ExtensionIndexService.class);
    private final SheetValidator validator = new SheetValidator(extensionIndex);

    @Test
    void keepsTheAddressesOnTheHostsOfTheSourceRelativeToItsSite() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);

        SheetReportRequest validated = validator.validated(report("romans", "fr",
                "https://www.romans.example/roman/saga/", "https://romans-miroir.example/roman/saga/1?page=2#top"));

        assertThat(validated.address()).isEqualTo("/roman/saga/");
        assertThat(validated.chapters()).extracting(SheetChapterRequest::address)
                .containsExactly("/roman/saga/1?page=2#top");
    }

    @Test
    void keepsAReportOfALanguageVariantUnderTheFamilyOfItsSite() {
        when(extensionIndex.requireSite("romans-be"))
                .thenReturn(new ExtensionSiteResponse("romans-be", "romans", "fr", ROMANS.hosts()));

        SheetReportRequest validated = validator.validated(report("romans-be", "fr", "/roman/saga", "/roman/saga/1"));

        assertThat(validated.source()).isEqualTo("romans");
        assertThat(validator.pageOf("romans-be", "/roman/saga")).isEqualTo(new SourcePage("romans", "/roman/saga"));
    }

    @Test
    void looksUpASourceTheIndexDoesNotListUnderItsOwnKey() {
        when(extensionIndex.requireSite("legacy")).thenThrow(new UnknownSourceException());

        assertThat(validator.pageOf("legacy", " /saga ")).isEqualTo(new SourcePage("legacy", "/saga"));
    }

    @Test
    void looksUpAPageUnderTheAddressAReportOfItIsKeptAt() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);

        assertThat(validator.pageOf("romans", "//www.romans.example/roman/saga").address()).isEqualTo("/roman/saga");
        assertThat(validator.pageOf("romans", "https://www.romans.example?id=1").address()).isEqualTo("/?id=1");
        assertThat(validator.pageOf("romans", "https://elsewhere.example/saga").address())
                .isEqualTo("https://elsewhere.example/saga");
    }

    @Test
    void keepsACoverOnAHostOfTheSourceAndDropsOneElsewhere() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);

        SheetReportRequest onSite = validator.validated(covered("https://romans-miroir.example/covers/saga.jpg"));
        SheetReportRequest elsewhere = validator.validated(covered("https://img.example/saga.jpg"));

        assertThat(onSite.coverUrl()).isEqualTo("https://romans-miroir.example/covers/saga.jpg");
        assertThat(elsewhere.coverUrl()).isNull();
    }

    @Test
    void keepsACoverOnASubdomainOrAHostOfTheCoversOfTheSourceAsTheSyncDoes() {
        when(extensionIndex.requireSite("romans")).thenReturn(new ExtensionSiteResponse("romans", "romans", "fr",
                ROMANS.hosts(), Set.of("www.romanscdn.example")));

        SheetReportRequest subdomain = validator.validated(covered("https://images.romans.example/saga.jpg"));
        SheetReportRequest cdn = validator.validated(covered("https://www.romanscdn.example/covers/saga.webp"));
        SheetReportRequest lookalike = validator.validated(covered("https://evilromans.example/saga.jpg"));

        assertThat(subdomain.coverUrl()).isEqualTo("https://images.romans.example/saga.jpg");
        assertThat(cdn.coverUrl()).isEqualTo("https://www.romanscdn.example/covers/saga.webp");
        assertThat(lookalike.coverUrl()).isNull();
    }

    @Test
    void keepsAnAddressFromTheRootOfTheSiteAsItIs() {
        assertThat(SheetValidator.addressOnSite(ROMANS, " /roman/saga ")).isEqualTo("/roman/saga");
        assertThat(SheetValidator.addressOnSite(ROMANS, "/roman/saga?page=2#top")).isEqualTo("/roman/saga?page=2#top");
        assertThat(SheetValidator.addressOnSite(ROMANS, "//WWW.Romans.example")).isEqualTo("/");
    }

    @Test
    void refusesARelativeAddressThatTheAppWouldReadOnAnotherHost() {
        for (String address : List.of("roman/saga", "@evil.example/roman/saga", ":1@evil.example/roman/saga",
                ".evil.example/roman/saga", "/\\evil.example/roman/saga", "?page=2", "/roman/saga\tevil",
                "/roman\n/saga", "https://www.romans.example//evil.example/roman/saga")) {
            assertThat(SheetValidator.addressOnSite(ROMANS, address)).as(address).isNull();
        }
    }

    @Test
    void refusesAReportWhosePageHasNoPathFromTheRoot() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);
        SheetReportRequest page = report("romans", "fr", "@evil.example/roman/saga", "/roman/saga/1");

        assertThatThrownBy(() -> validator.validated(page)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code().name()).isEqualTo("ADDRESS_NOT_ON_SOURCE"));
    }

    @Test
    void refusesAnAddressOnAnotherSiteOrOfAnotherScheme() {
        for (String address : List.of("https://elsewhere.example/roman/saga", "//elsewhere.example/saga",
                "ftp://www.romans.example/saga", "javascript:alert(1)", "https://www.romans.example:bad/saga")) {
            assertThat(SheetValidator.addressOnSite(ROMANS, address)).as(address).isNull();
        }
    }

    @Test
    void leavesOutAloneAChapterWhoseAddressIsNotOneOfTheSite() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);
        List<SheetChapterRequest> chapters = Stream.of("/roman/saga/1", "https://elsewhere.example/2",
                "@evil.example/3", "", "/roman/saga/" + "4".repeat(512), "/roman/saga/5")
                .map(address -> new SheetChapterRequest(address, "One", null, null)).toList();

        SheetReportRequest validated = validator.validated(new SheetReportRequest("romans", "/roman/saga", "fr",
                "Saga", null, null, null, chapters));

        assertThat(validated.chapters()).extracting(SheetChapterRequest::address)
                .containsExactly("/roman/saga/1", "/roman/saga/5");
    }

    @Test
    void refusesALanguageTheSourceDoesNotPublishIn() {
        when(extensionIndex.requireSite("romans")).thenReturn(ROMANS);
        SheetReportRequest report = report("romans", "en", "/roman/saga", "/roman/saga/1");

        assertThatThrownBy(() -> validator.validated(report)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code().name()).isEqualTo("SOURCE_LANGUAGE_MISMATCH"));
    }

    @Test
    void acceptsEveryLanguageOfASiteOfSeveral() {
        when(extensionIndex.requireSite("polyglot"))
                .thenReturn(new ExtensionSiteResponse("polyglot", "polyglot", "all", Set.of("polyglot.example")));

        SheetReportRequest validated = validator.validated(report("polyglot", "pt-BR", "/saga", "/saga/1"));

        assertThat(validated.language()).isEqualTo("pt-BR");
    }

    @Test
    void refusesASourceTheIndexDoesNotList() {
        when(extensionIndex.requireSite("legacy")).thenThrow(new UnknownSourceException());
        SheetReportRequest report = report("legacy", "en", "saga", "saga/1");

        assertThatThrownBy(() -> validator.validated(report)).isInstanceOf(UnknownSourceException.class);
    }

    @Test
    void keepsAReportOfARepositoryAsItsExtensionGivesItWithoutAskingTheIndex() {
        List<SheetChapterRequest> chapters = Stream.of("https://example.org/book?id=4&c=1", " 2 ", "", "3\n4",
                "5".repeat(513), "/a|b").map(address -> new SheetChapterRequest(address, "One", null, null)).toList();

        SheetReportRequest validated = validator.validated(new SheetReportRequest("lnreader:royalroad",
                "https://example.org/book?id=4", "all", "Saga", null, "https://anywhere.example/c.jpg", null, chapters));

        assertThat(validated.source()).isEqualTo("lnreader:royalroad");
        assertThat(validated.address()).isEqualTo("https://example.org/book?id=4");
        assertThat(validated.language()).isEqualTo("all");
        assertThat(validated.coverUrl()).isEqualTo("https://anywhere.example/c.jpg");
        assertThat(validated.chapters()).extracting(SheetChapterRequest::address)
                .containsExactly("https://example.org/book?id=4&c=1", " 2 ", "/a|b");
        assertThat(validator.pageOf("lnreader:royalroad", " 2 ")).isEqualTo(new SourcePage("lnreader:royalroad", " 2 "));
        verifyNoInteractions(extensionIndex);
    }

    @Test
    void refusesAReportOfARepositoryWhosePageHasNoAddressOnOneLine() {
        SheetReportRequest page = report("lnreader:royalroad", "en", "novel\nabc", "1");

        assertThatThrownBy(() -> validator.validated(page)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code().name()).isEqualTo("ADDRESS_NOT_ON_SOURCE"));
    }

    private static SheetReportRequest covered(String cover) {
        return new SheetReportRequest("romans", "/roman/saga", "fr", "Saga", null, cover, null, List.of());
    }

    private static SheetReportRequest report(String source, String language, String address, String chapter) {
        return new SheetReportRequest(source, address, language, "Saga", null, null, null,
                List.of(new SheetChapterRequest(chapter, "One", null, null)));
    }
}
