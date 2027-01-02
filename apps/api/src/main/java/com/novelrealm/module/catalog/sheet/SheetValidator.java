package com.novelrealm.module.catalog.sheet;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.novelrealm.module.catalog.edition.EditionService.SourcePage;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;
import com.novelrealm.module.catalog.extension.UnknownSourceException;
import com.novelrealm.module.catalog.failure.CatalogErrorKind;
import com.novelrealm.module.catalog.sheet.SheetReportRequest.SheetChapterRequest;
import com.novelrealm.platform.web.ApiException;

/**
 * The checks of a report against the site of its source, beyond the shape its record checks: the source is one of the
 * extensions, publishes in the language reported, and the address of the novel is on its site. A chapter whose address
 * is not one of the site is left out alone, so that one entry a source lists wrong never keeps its novel from the
 * catalogue. The source is kept under its family key, so that the language variants of one site, which share its host
 * and its novels, name one edition. An address on one of its hosts is kept relative to it, as the app stores it, so
 * that both forms name the same page, and must then be a path of its site as {@link SiteAddressValidator} says, the
 * rule the sync applies too. A cover is kept only on a host the source serves its covers from, by the rule of the sync
 * too: every member sees it.
 *
 * <p>The server knows nothing of a source of a repository but its name: its novels are checked by their form alone, its
 * addresses kept as the extension gives them.
 */
@Component
class SheetValidator {

    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");
    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");
    private static final String NETWORK_PATH = "//";
    private static final String SECURE_SCHEME = "https:";
    private static final String ROOT = "/";

    private final ExtensionIndexService extensionIndex;

    SheetValidator(ExtensionIndexService extensionIndex) {
        this.extensionIndex = extensionIndex;
    }

    /**
     * The report under the family key of its source, with every address relative to the site of its source, the
     * chapters without one left out, and its cover dropped when it is on another host. The report of a source of a
     * repository keeps its name and its addresses.
     *
     * @throws UnknownSourceException when the index lists no such source
     * @throws ApiException {@code SOURCE_LANGUAGE_MISMATCH} when the source does not publish in the language reported,
     *     {@code ADDRESS_NOT_ON_SOURCE} when the address of the novel is not one of the site
     */
    SheetReportRequest validated(SheetReportRequest report) {
        if (SourceKeyValidator.isOfRepository(report.source())) {
            return kept(report, report.source(), address -> addressAsGiven(report.source(), address),
                    SiteAddressValidator.secureCover(report.coverUrl()));
        }

        ExtensionSiteResponse site = extensionIndex.requireSite(report.source());

        if (!site.publishesIn(report.language())) {
            throw new ApiException(CatalogErrorKind.SOURCE_LANGUAGE_MISMATCH);
        }

        return kept(report, site.family(), address -> addressOnSite(site, address),
                SiteAddressValidator.coverOnSite(site, report.coverUrl()));
    }

    /** The report under this source and with this cover, its addresses as {@code addressOf} keeps them, null for none. */
    private static SheetReportRequest kept(SheetReportRequest report, String source,
            Function<String, @Nullable String> addressOf, @Nullable String cover) {
        String address = addressOf.apply(report.address());

        if (address == null) {
            throw new ApiException(CatalogErrorKind.ADDRESS_NOT_ON_SOURCE);
        }

        List<SheetChapterRequest> chapters = report.chapters().stream()
                .flatMap(chapter -> Optional.ofNullable(addressOf.apply(chapter.address())).stream()
                        .map(kept -> new SheetChapterRequest(kept, chapter.name(), chapter.number(),
                                chapter.publishedAt())))
                .toList();

        return new SheetReportRequest(source, address, report.language(), report.title(), report.author(), cover,
                report.joinWorkId(), chapters);
    }

    /**
     * The page a lookup asks about, named as a report of it is kept. One no report could name, of a source the index
     * does not list or off its site, stays as asked, and the catalogue holds none such.
     */
    SourcePage pageOf(String source, String address) {
        if (SourceKeyValidator.isOfRepository(source)) {
            return new SourcePage(source, address);
        }

        try {
            ExtensionSiteResponse site = extensionIndex.requireSite(source);
            String kept = addressOnSite(site, address);

            return new SourcePage(site.family(), kept == null ? address.strip() : kept);
        } catch (UnknownSourceException unknown) {
            return new SourcePage(source, address.strip());
        }
    }

    /**
     * The address relative to the site: as it is when it names no host, else its path, query and fragment; null unless
     * it is on a host of the site and gives a path from its root.
     */
    static @Nullable String addressOnSite(ExtensionSiteResponse site, String address) {
        String trimmed = address.strip();
        String absolute = trimmed.startsWith(NETWORK_PATH) ? SECURE_SCHEME + trimmed : trimmed;

        if (!SCHEME.matcher(absolute).find()) {
            return sitePath(trimmed);
        }

        URI page = parsed(absolute);

        return page != null && isOn(site, page) ? sitePath(pathOf(page)) : null;
    }

    private static @Nullable String addressAsGiven(String source, String address) {
        return SiteAddressValidator.isAddressAt(source, address) ? address : null;
    }

    private static boolean isOn(ExtensionSiteResponse site, URI page) {
        String host = page.getHost();

        return page.getScheme() != null && WEB_SCHEMES.contains(page.getScheme().toLowerCase(Locale.ROOT))
                && host != null && site.isServedBy(host);
    }

    private static @Nullable String sitePath(String path) {
        return SiteAddressValidator.isSitePath(path) ? path : null;
    }

    private static String pathOf(URI page) {
        String path = page.getRawPath() == null || page.getRawPath().isEmpty() ? ROOT : page.getRawPath();
        String query = page.getRawQuery() == null ? "" : "?" + page.getRawQuery();
        String fragment = page.getRawFragment() == null ? "" : "#" + page.getRawFragment();

        return path + query + fragment;
    }

    private static @Nullable URI parsed(String address) {
        try {
            return new URI(address);
        } catch (URISyntaxException malformed) {
            return null;
        }
    }
}
