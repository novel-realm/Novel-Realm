package com.novelrealm.module.catalog.sheet;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.catalog.edition.EditionResponse;
import com.novelrealm.module.catalog.edition.EditionService;
import com.novelrealm.module.catalog.edition.EditionService.SourceAddress;
import com.novelrealm.module.catalog.novel.NovelCatalogService;

/**
 * The work and the edition of a reported sheet: a page of a source nobody reported creates both, or joins the work a
 * migration names as one more of its editions. Every member reads the fields of a work, so only the member who created
 * its default edition rewrites them, at most every {@link #FIELDS_REFRESH}; any other report leaves them, unless that
 * member deleted their account: the next one to report the edition then takes their place.
 */
@Service
class SheetEditionService {

    /** How long the fields of a sheet stay as a report wrote them. */
    static final Duration FIELDS_REFRESH = Duration.ofHours(6);

    private static final Logger log = LoggerFactory.getLogger(SheetEditionService.class);

    private final EditionService editions;
    private final NovelCatalogService novels;
    private final AttemptThrottleService throttle;

    SheetEditionService(EditionService editions, NovelCatalogService novels, AttemptThrottleService throttle) {
        this.editions = editions;
        this.novels = novels;
        this.throttle = throttle;
    }

    /**
     * The edition of the sheet, created with its work when nobody reported it, the fields of its work written again
     * when the member who maintains it reports it once they are {@link #FIELDS_REFRESH} old. The reports of one page
     * wait for each other until their transaction ends. A page already known keeps its work, whatever work the report
     * names to join.
     *
     * @throws com.novelrealm.module.account.throttle.TooManyAttemptsException when the report would create an edition
     *     and the member created too many within the hour
     */
    @Transactional(propagation = Propagation.MANDATORY)
    ReportedEdition editionOf(SheetReportRequest report, Long reporterId) {
        SourceAddress at = new SourceAddress(report.source(), report.address(), report.language());
        editions.lockAddress(at.page());

        Optional<EditionResponse> known = editions.findAt(at.page());
        String title = report.title().strip();
        String author = Objects.requireNonNullElse(report.author(), "").strip();

        if (known.isEmpty()) {
            throttle.requireSheetCreationAllowed(reporterId);

            Long novelId = joinedWork(report).orElseGet(() -> novels.create(title, author, report.coverUrl()));
            log.info("Sheet {} {} reported first, as novel {}.", at.source(), at.address(), novelId);

            return new ReportedEdition(editions.create(novelId, at, reporterId), true);
        }

        EditionResponse edition = known.get();

        if (editions.defaultEditionOf(edition.novelId()).equals(edition.id())
                && editions.takeFieldsWrite(edition.id(), reporterId, FIELDS_REFRESH)) {
            novels.rewriteFields(edition.novelId(), title, author, report.coverUrl());
        }

        return new ReportedEdition(edition, false);
    }

    /** The work a migration reports its target into, followed through merges, while it exists. */
    private Optional<Long> joinedWork(SheetReportRequest report) {
        return Optional.ofNullable(report.joinWorkId()).flatMap(novels::currentWorkId);
    }

    /**
     * The edition of a report.
     *
     * @param created whether the report created it
     */
    record ReportedEdition(EditionResponse edition, boolean created) {}
}
