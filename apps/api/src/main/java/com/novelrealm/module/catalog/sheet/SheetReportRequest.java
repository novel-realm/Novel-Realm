package com.novelrealm.module.catalog.sheet;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;

/**
 * The sheet of a novel as the app read it on a source, with the chapters it listed. A report may carry the whole list
 * or a slice of it: each call adds the chapters the edition does not hold yet.
 *
 * @param source      the key of the source in the index of the extensions, such as {@code chikari}, or the fixed name
 *                    of a source of a repository, such as {@code lnreader:royalroad}
 * @param address     the address of the novel at the source, relative to its site or on one of its hosts; as the
 *                    extension gives it for a source of a repository, and kept so
 * @param language    the language the source publishes the novel in, a BCP 47 tag such as {@code en}, or {@code all} for
 *                    a source of a repository that publishes in several
 * @param author      null or blank when the source names no author
 * @param coverUrl    an https address, null when the source has no cover
 * @param joinWorkId  the work a page nobody reported yet joins as one of its editions, rather than a work of its own:
 *                    the work the member migrated from; null for any other report, and ignored once the page is known
 */
public record SheetReportRequest(
        @NotBlank @Size(max = SourceKeyValidator.MAX_LENGTH) @Pattern(regexp = SourceKeyValidator.SOURCE_KEY)
        String source,
        @NotBlank @Size(max = 512) String address,
        @NotBlank @Size(max = 16) @Pattern(regexp = LANGUAGE_TAG) String language,
        @NotBlank @Size(max = 255) String title,
        @Nullable @Size(max = 255) String author,
        @Nullable @Size(max = SiteAddressValidator.MAX_COVER_LENGTH)
        @Pattern(regexp = SiteAddressValidator.SECURE_ADDRESS) String coverUrl,
        @Nullable @Positive Long joinWorkId,
        @NotNull @Size(max = 2_000) List<@NotNull @Valid SheetChapterRequest> chapters) {

    static final String LANGUAGE_TAG = "^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$";

    /**
     * A chapter as the source lists it.
     *
     * @param address     its address at the source, relative to its site or on one of its hosts; the key of the
     *                    chapter within its edition. A chapter whose address is on another site, is no path from the
     *                    root of the site or is longer than 512 characters is left out, and the rest of the sheet kept.
     *                    A source of a repository gives any line of text, kept as it is
     * @param name        its title at the source, null or blank when it has none
     * @param number      the number the source gives it, decimals included, null when it gives none
     * @param publishedAt when the source published it, null when it does not say
     */
    public record SheetChapterRequest(
            @NotNull String address,
            @Nullable @Size(max = 1_000) String name,
            @Nullable @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal number,
            @Nullable Instant publishedAt) {}
}
