package com.novelrealm.module.catalog.extension;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SiteAddressValidatorTest {

    private static final ExtensionSiteResponse ROYAL = new ExtensionSiteResponse("royal", "royal", "en",
            Set.of("www.royal.example"), Set.of("www.royalcdn.example"));
    private static final String REPOSITORY_SOURCE = "lnreader:royalroad";

    @ParameterizedTest
    @ValueSource(strings = {"/", "/novel/saga", "/works/123/chapters/456?view_adult=true", "/roman/l'été"})
    void aPathFromTheRootOfItsSiteIsAnAddress(String address) {
        assertThat(SiteAddressValidator.isSitePath(address)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "novel/saga", "//evil.example/x", "/\\evil.example", "https://site/novel",
        "@evil.example/x", "/novel\nsaga", "/novel\u0000"})
    void anAddressThatCouldLeadToAnotherHostOrHoldsAControlCharacterIsRefused(String address) {
        assertThat(SiteAddressValidator.isSitePath(address)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "novel/abc", "https://example.org/book?id=4", "/a|b", " /saga ", "//cdn/x", "\u7ae0"})
    void aSourceOfARepositoryNamesAPageAsItsExtensionDoesAndASiteOfTheIndexOnlyByItsPath(String address) {
        assertThat(SiteAddressValidator.isAddressAt(REPOSITORY_SOURCE, address)).isTrue();
        assertThat(SiteAddressValidator.isAddressAt("royal", address)).isEqualTo(address.equals("/a|b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "novel\nabc", "novel\u0000", "novel\u0085abc", "novel\u2028abc"})
    void aBlankAddressOrOneOfSeveralLinesNamesNoPageOfARepository(String address) {
        assertThat(SiteAddressValidator.isAddressAt(REPOSITORY_SOURCE, address)).isFalse();
    }

    @Test
    void anAddressOfARepositoryIsBoundedAsTheOthers() {
        String longest = "a".repeat(SiteAddressValidator.MAX_LENGTH);

        assertThat(SiteAddressValidator.isAddressAt(REPOSITORY_SOURCE, longest)).isTrue();
        assertThat(SiteAddressValidator.isAddressAt(REPOSITORY_SOURCE, longest + "a")).isFalse();
        assertThat(SiteAddressValidator.isAddressAt(REPOSITORY_SOURCE, null)).isFalse();
    }

    @Test
    void anAddressLongerThanTheRowsHoldOrMissingIsRefused() {
        String longest = "/" + "a".repeat(SiteAddressValidator.MAX_LENGTH - 1);

        assertThat(SiteAddressValidator.isSitePath(longest)).isTrue();
        assertThat(SiteAddressValidator.isSitePath(longest + "a")).isFalse();
        assertThat(SiteAddressValidator.isSitePath(null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://www.royal.example/c.jpg", "https://royal.example/c.jpg",
        "https://cdn.royal.example/c.jpg", "http://www.royalcdn.example/covers/c.webp?time=1",
        "https://img.royalcdn.example/c.jpg", "https://CDN.Royal.Example/c.jpg"})
    void aCoverOnAHostOfTheSiteOrOfItsCoversOrOnASubdomainOfOneIsKept(String cover) {
        assertThat(SiteAddressValidator.coverOnSite(ROYAL, cover)).isEqualTo(cover);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evilroyal.example/c.jpg", "https://royal.example.evil.test/c.jpg",
        "https://img.example/c.jpg", "ftp://cdn.royal.example/c.jpg", "/covers/c.jpg", "https://", "https://a b/c"})
    void aCoverElsewhereOrNotOnTheWebIsLeftOut(String cover) {
        assertThat(SiteAddressValidator.coverOnSite(ROYAL, cover)).isNull();
    }

    @Test
    void noCoverStaysNone() {
        assertThat(SiteAddressValidator.coverOnSite(ROYAL, null)).isNull();
        assertThat(SiteAddressValidator.secureCover(null)).isNull();
    }

    @Test
    void aCoverOfARepositoryIsKeptOnAnyHostInHttps() {
        String longest = "https://img.example/" + "c".repeat(SiteAddressValidator.MAX_COVER_LENGTH - 20);

        assertThat(SiteAddressValidator.secureCover("https://img.example/a|b.jpg")).isEqualTo("https://img.example/a|b.jpg");
        assertThat(SiteAddressValidator.secureCover(longest)).isEqualTo(longest);
        assertThat(SiteAddressValidator.secureCover(longest + "c")).isNull();
        assertThat(SiteAddressValidator.secureCover("http://img.example/c.jpg")).isNull();
        assertThat(SiteAddressValidator.secureCover("/covers/c.jpg")).isNull();
    }
}
