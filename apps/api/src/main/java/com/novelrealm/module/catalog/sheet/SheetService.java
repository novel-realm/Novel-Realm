package com.novelrealm.module.catalog.sheet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.catalog.edition.EditionResponse;
import com.novelrealm.module.catalog.edition.EditionService;
import com.novelrealm.module.catalog.edition.EditionService.SourcePage;
import com.novelrealm.module.catalog.edition.KnownEditionProjection;
import com.novelrealm.module.catalog.sheet.SheetChapterService.AddedChapters;
import com.novelrealm.module.catalog.sheet.SheetEditionService.ReportedEdition;
import com.novelrealm.module.catalog.sheet.SheetLookupRequest.SheetAddressRequest;

/**
 * The report of a sheet, in one transaction: the member may report, the source and the addresses are those of an
 * extension, then the work, its edition and the new chapters are stored, and the members' own rows of that novel learn
 * their ids. A report of the same page waits for the one under way, so that two members reporting it together create
 * one work.
 */
@Service
class SheetService {

    private final UserDirectoryService directory;
    private final AttemptThrottleService throttle;
    private final SheetValidator validator;
    private final SheetEditionService sheetEditions;
    private final SheetChapterService sheetChapters;
    private final EditionService editions;
    private final ApplicationEventPublisher events;

    SheetService(UserDirectoryService directory, AttemptThrottleService throttle, SheetValidator validator,
            SheetEditionService sheetEditions, SheetChapterService sheetChapters, EditionService editions,
            ApplicationEventPublisher events) {
        this.directory = directory;
        this.throttle = throttle;
        this.validator = validator;
        this.sheetEditions = sheetEditions;
        this.sheetChapters = sheetChapters;
        this.editions = editions;
        this.events = events;
    }

    /**
     * Stores what a member read of a novel on a source: the first report of a page creates its edition, with its work
     * or in the work a migration names, and a later one adds the chapters the edition does not hold yet.
     *
     * @throws com.novelrealm.module.account.throttle.TooManyAttemptsException when the member reported too many
     *     sheets within the hour
     */
    @Transactional
    SheetReportResponse report(String email, SheetReportRequest request) {
        Long reporterId = directory.requireIdByEmail(email);
        directory.lockWriter(reporterId);
        throttle.requireSheetReportAllowed(reporterId);

        SheetReportRequest report = validator.validated(request);
        ReportedEdition reported = sheetEditions.editionOf(report, reporterId);
        EditionResponse edition = reported.edition();

        // Older apps report a novel of a variant under the key and the language of its family, which would undo this
        if (!request.source().equals(report.source())) {
            editions.correctLanguage(edition.id(), report.language());
        }

        AddedChapters chapters = sheetChapters.add(edition, report.chapters(), reporterId);

        if (reported.created() || !chapters.added().isEmpty()) {
            events.publishEvent(new SheetStoredEvent(edition.novelId(), edition.id(), edition.source(),
                    edition.address(), reported.created(), chapters.added()));
        }

        return new SheetReportResponse(edition.novelId(), edition.id(), reported.created(), chapters.added().size(),
                chapters.chapters());
    }

    /**
     * The novels known among these pages of sources, with the rating and the readers of their work; an unknown one is
     * left out. A page of a language variant of a site is found under the family of the site, and answered under the
     * key the request gave.
     */
    @Transactional(readOnly = true)
    List<SheetLookupResponse> lookup(SheetLookupRequest request) {
        Map<SourcePage, List<SheetAddressRequest>> asked = new LinkedHashMap<>();

        for (SheetAddressRequest entry : request.entries()) {
            SourcePage page = validator.pageOf(entry.source(), entry.address());
            asked.computeIfAbsent(page, key -> new ArrayList<>()).add(entry);
        }

        List<SheetLookupResponse> known = new ArrayList<>();

        for (KnownEditionProjection edition : editions.findKnown(asked.keySet())) {
            asked.getOrDefault(new SourcePage(edition.source(), edition.address()), List.of()).stream()
                    .map(SheetAddressRequest::source).distinct()
                    .forEach(source -> known.add(new SheetLookupResponse(source, edition.address(), edition.novelId(),
                            edition.editionId(), edition.averageRating(), edition.ratingCount(),
                            edition.readerCount())));
        }

        return known;
    }
}
