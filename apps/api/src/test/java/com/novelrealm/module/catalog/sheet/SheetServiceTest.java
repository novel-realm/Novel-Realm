package com.novelrealm.module.catalog.sheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.account.throttle.TooManyAttemptsException;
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
import com.novelrealm.platform.web.ApiException;

/**
 * The sheet pipeline on the database: one member's report is enough for a chapter, chapters are only ever added, the
 * member who created an edition alone rewrites the fields of its work, and the language variants of a site share its
 * editions under the family key.
 */
@DataJpaTest
@RecordApplicationEvents
@Import({PostgresContainerConfiguration.class, SheetService.class, SheetValidator.class, SheetEditionService.class,
        SheetChapterService.class, EditionService.class, EditionChapterService.class, WorkMergeLogService.class,
        NovelCatalogService.class})
class SheetServiceTest {

    static final String EMAIL = "reader@example.com";
    static final String SOURCE = "romans";
    static final String VARIANT = "romans-be";
    static final String ADDRESS = "/roman/saga";

    private static final String ENGLISH_VARIANT = "romans-en";
    private static final Set<String> HOSTS = Set.of("www.romans.example");

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private SheetService sheets;

    @Autowired
    private ApplicationEvents events;

    @MockitoBean
    private UserDirectoryService directory;

    @MockitoBean
    private AttemptThrottleService throttle;

    @MockitoBean
    private ExtensionIndexService extensionIndex;

    private long reporterId;

    @BeforeEach
    void signIn() {
        reporterId = member(entities, "reader");
        when(directory.requireIdByEmail(EMAIL)).thenReturn(reporterId);
        when(extensionIndex.requireSite(SOURCE)).thenReturn(new ExtensionSiteResponse(SOURCE, SOURCE, "fr", HOSTS));
        when(extensionIndex.requireSite(VARIANT)).thenReturn(new ExtensionSiteResponse(VARIANT, SOURCE, "fr", HOSTS));
        when(extensionIndex.requireSite(ENGLISH_VARIANT))
                .thenReturn(new ExtensionSiteResponse(ENGLISH_VARIANT, SOURCE, "en", HOSTS));
        when(extensionIndex.requireSite("ailleurs")).thenThrow(new UnknownSourceException());
    }

    @Test
    void createsTheWorkAndItsEditionOnTheFirstReportOfAPage() {
        SheetReportRequest report = new SheetReportRequest(SOURCE, "https://www.romans.example/roman/saga", "fr",
                " Saga ", "Author", "https://www.romans.example/saga.jpg", null,
                List.of(chapter("1", "Opening", "1")));

        SheetReportResponse created = sheets.report(EMAIL, report);

        assertThat(created.created()).isTrue();
        assertThat(created.added()).isEqualTo(1);
        assertThat(row("SELECT title, author, cover_image_url FROM novels WHERE id = :id", created.novelId()))
                .containsExactly("Saga", "Author", "https://www.romans.example/saga.jpg");
        assertThat(row("SELECT novel_id, source, address, language, reported_by FROM novel_editions WHERE id = :id",
                created.editionId())).containsExactly(created.novelId(), SOURCE, ADDRESS, "fr", reporterId);
        assertThat(row("SELECT title, address, reported_by FROM chapters WHERE edition_id = :id", created.editionId()))
                .containsExactly("Opening", "/roman/saga/1", reporterId);
    }

    @Test
    void aCoverIsKeptUpToTheLengthTheSyncKeeps() {
        String cover = "https://www.romans.example/" + "%C3%A9".repeat(78) + "12345";

        SheetReportResponse created = sheets.report(EMAIL, new SheetReportRequest(SOURCE, ADDRESS, "fr", "Saga", null,
                cover, null, List.of()));

        assertThat(cover).hasSize(500);
        assertThat(row("SELECT title, cover_image_url FROM novels WHERE id = :id", created.novelId()))
                .containsExactly("Saga", cover);
    }

    @Test
    void aSecondMembersReportAddsItsChaptersForEveryoneAndLeavesTheFields() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1"))));
        reportedAgo(first.editionId(), SheetEditionService.FIELDS_REFRESH.plus(Duration.ofMinutes(1)));
        String mallory = otherMember("mallory");

        SheetReportResponse second = sheets.report(mallory, new SheetReportRequest(SOURCE, ADDRESS, "fr", "Slur",
                "Someone", null, null, List.of(chapter("1", "Opening", "1"), chapter("2", "Road", "2"))));

        assertThat(second.created()).isFalse();
        assertThat(second.added()).isEqualTo(1);
        assertThat(row("SELECT title, author FROM novels WHERE id = :id", first.novelId()))
                .containsExactly("Saga", "Author");
        assertThat(row("SELECT title, reported_by FROM chapters WHERE address = :id", "/roman/saga/2"))
                .containsExactly("Road", directory.requireIdByEmail(mallory));
    }

    @Test
    void theCreatorsReportRewritesTheFieldsOfTheWorkOnceSixHoursPassed() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of()));

        sheets.report(EMAIL, retitled("Saga, renamed"));

        assertThat(single("SELECT title FROM novels WHERE id = :id", first.novelId())).isEqualTo("Saga");

        reportedAgo(first.editionId(), SheetEditionService.FIELDS_REFRESH.plus(Duration.ofMinutes(1)));
        sheets.report(EMAIL, retitled("Saga, renamed"));

        assertThat(single("SELECT title FROM novels WHERE id = :id", first.novelId())).isEqualTo("Saga, renamed");

        sheets.report(EMAIL, retitled("Saga, again"));

        assertThat(single("SELECT title FROM novels WHERE id = :id", first.novelId())).isEqualTo("Saga, renamed");
    }

    @Test
    void theNextMemberToReportAnEditionWithoutAReporterTakesItOver() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of()));
        reportedAgo(first.editionId(), SheetEditionService.FIELDS_REFRESH.plus(Duration.ofMinutes(1)));
        forgetReporter(first.editionId());
        String bruno = otherMember("bruno");

        sheets.report(bruno, retitled("Saga, renamed"));

        assertThat(single("SELECT title FROM novels WHERE id = :id", first.novelId())).isEqualTo("Saga, renamed");
        assertThat(single("SELECT reported_by FROM novel_editions WHERE id = :id", first.editionId()))
                .isEqualTo(directory.requireIdByEmail(bruno));

        reportedAgo(first.editionId(), SheetEditionService.FIELDS_REFRESH.plus(Duration.ofMinutes(1)));
        sheets.report(EMAIL, retitled("Slur"));

        assertThat(single("SELECT title FROM novels WHERE id = :id", first.novelId())).isEqualTo("Saga, renamed");
    }

    @Test
    void aReportOfAnEditionAMergeBroughtInLeavesTheFieldsOfItsWork() {
        SheetReportResponse saga = sheets.report(EMAIL, report(List.of()));
        SheetReportResponse joined = sheets.report(EMAIL, joining("/roman/saga-bis", saga.novelId()));
        reportedAgo(joined.editionId(), SheetEditionService.FIELDS_REFRESH.plus(Duration.ofMinutes(1)));

        sheets.report(EMAIL, new SheetReportRequest(SOURCE, "/roman/saga-bis", "fr", "Other", null, null, null,
                List.of()));

        assertThat(single("SELECT title FROM novels WHERE id = :id", saga.novelId())).isEqualTo("Saga");
    }

    @Test
    void aFirstReportJoinsTheWorkItNamesAndCreatesOneWhenThatWorkIsGone() {
        SheetReportResponse saga = sheets.report(EMAIL, report(List.of()));

        SheetReportResponse joined = sheets.report(EMAIL, joining("/roman/saga-bis", saga.novelId()));
        SheetReportResponse alone = sheets.report(EMAIL, joining("/roman/autre", saga.novelId() + 1_000));

        assertThat(joined.created()).isTrue();
        assertThat(joined.novelId()).isEqualTo(saga.novelId());
        assertThat(joined.editionId()).isNotEqualTo(saga.editionId());
        assertThat(alone.novelId()).isNotIn(saga.novelId(), saga.novelId() + 1_000);
    }

    @Test
    void aReportOfAnAddressAnotherWorkHoldsKeepsThatWorkWhateverWorkItNamesToJoin() {
        SheetReportResponse saga = sheets.report(EMAIL, report(List.of()));
        SheetReportResponse other = sheets.report(EMAIL, new SheetReportRequest(SOURCE, "/roman/autre", "fr",
                "Autre", null, null, null, List.of()));

        SheetReportResponse again = sheets.report(EMAIL, joining("/roman/autre", saga.novelId()));

        assertThat(again.created()).isFalse();
        assertThat(again.novelId()).isEqualTo(other.novelId());
        assertThat(again.editionId()).isEqualTo(other.editionId());
    }

    @Test
    void aDeltaAddsTheNewChaptersAfterTheLastAndMarksLateANewOneListedBeforeAHeldOne() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"),
                chapter("3", "Three", "3"))));

        SheetReportResponse delta = sheets.report(EMAIL, report(List.of(chapter("4", "Four", "4"))));
        SheetReportResponse complete = sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"),
                chapter("2", "Two", "2"), chapter("3", "Three", "3"), chapter("4", "Four", "4"),
                chapter("5", "Five", "5"))));

        assertThat(delta.added()).isEqualTo(1);
        assertThat(complete.added()).isEqualTo(2);
        assertThat(complete.chapters()).extracting(ReportedChapterResponse::chapterNumber)
                .containsExactly(1, 4, 2, 3, 5);
        assertThat(column("SELECT address FROM chapters WHERE edition_id = :id AND listed_late ORDER BY id",
                first.editionId())).containsExactly("/roman/saga/2");
    }

    @Test
    void numbersTheChaptersInTheOrderOfTheReportKeepingTheDecimalsAndTheFirstWriterOfAnAddress() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1"),
                chapter("1", "Duplicate", "7"), chapter("1-5", "Interlude", "1.5"))));

        SheetReportResponse later = sheets.report(EMAIL, report(List.of(chapter("1", "Renamed", "9"))));

        assertThat(first.chapters()).extracting(ReportedChapterResponse::sourceNumber)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1"), new BigDecimal("1.5"));
        assertThat(later.chapters()).containsExactly(first.chapters().getFirst());
        assertThat(column("SELECT title FROM chapters WHERE edition_id = :id ORDER BY chapter_number",
                first.editionId())).containsExactly("Opening", "Interlude");
    }

    @Test
    void takesADateOfPublicationToComeAsTheTimeOfTheReport() {
        SheetReportResponse report = sheets.report(EMAIL, report(List.of(new SheetChapterRequest(ADDRESS + "/1",
                "One", null, Instant.now().plus(Duration.ofDays(30))))));

        long published = ((Number) single("SELECT CAST(extract(epoch FROM published_at) AS bigint) FROM chapters "
                + "WHERE edition_id = :id", report.editionId())).longValue();

        assertThat(published).isLessThan(Instant.now().plus(Duration.ofMinutes(1)).getEpochSecond());
    }

    @Test
    void refusesAReportThatWouldFillTheEditionPastItsLimit() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of(chapter("0", "Prologue", "0"))));
        fill(first, 2, SheetChapterService.MAX_CHAPTERS_PER_EDITION - 1);

        SheetReportRequest overflowing = report(List.of(chapter("a", "A", null), chapter("b", "B", null)));

        assertThatThrownBy(() -> sheets.report(EMAIL, overflowing)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code().name()).isEqualTo("EDITION_FULL"));
        assertThat(sheets.report(EMAIL, report(List.of(chapter("a", "A", null)))).added()).isEqualTo(1);
    }

    @Test
    void refusesTheEditionAReportWouldCreatePastTheLimitOfTheMemberButNotAReportOfAKnownPage() {
        sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1"))));
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(20)))
                .when(throttle).requireSheetCreationAllowed(anyLong());
        SheetReportRequest unknownPage = new SheetReportRequest(SOURCE, "/roman/autre", "fr", "Autre", null, null,
                null, List.of());

        SheetReportResponse known = sheets.report(EMAIL, report(List.of(chapter("2", "Road", "2"))));

        assertThat(known.added()).isEqualTo(1);
        assertThatThrownBy(() -> sheets.report(EMAIL, unknownPage)).isInstanceOf(TooManyAttemptsException.class);
        assertThat(single("SELECT count(*) FROM novel_editions WHERE address = :id", "/roman/autre")).isEqualTo(0L);
    }

    @Test
    void countsTheChaptersAReportAddsAgainstTheLimitOfItsMember() {
        sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1"))));
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(20)))
                .when(throttle).requireSheetChaptersAllowed(anyLong(), eq(2));

        SheetReportResponse again = sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1"))));

        assertThat(again.added()).isZero();
        assertThatThrownBy(() -> sheets.report(EMAIL, report(List.of(chapter("2", "Two", "2"),
                chapter("3", "Three", "3"))))).isInstanceOf(TooManyAttemptsException.class);
        verify(throttle).requireSheetChaptersAllowed(reporterId, 1);
    }

    @Test
    void refusesAReportPastTheLimitOfTheMemberBeforeStoringAnything() {
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(20)))
                .when(throttle).requireSheetReportAllowed(anyLong());

        assertThatThrownBy(() -> sheets.report(EMAIL, report(List.of(chapter("1", "Opening", "1")))))
                .isInstanceOf(TooManyAttemptsException.class);
        assertThat(single("SELECT count(*) FROM novel_editions WHERE source = :id", SOURCE)).isEqualTo(0L);
    }

    @Test
    void aVariantOfASiteReportsUnderItsFamilyAndFindsTheEditionOfTheSite() {
        SheetReportResponse site = sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"))));

        SheetReportResponse variant = sheets.report(EMAIL, new SheetReportRequest(VARIANT, ADDRESS, "fr", "Saga",
                "Author", null, null, List.of(chapter("1", "One", "1"), chapter("2", "Two", "2"))));

        assertThat(variant.created()).isFalse();
        assertThat(variant.editionId()).isEqualTo(site.editionId());
        assertThat(column("SELECT DISTINCT source FROM novel_editions WHERE novel_id = :id", site.novelId()))
                .containsExactly(SOURCE);
    }

    @Test
    void aReportOfALanguageVariantCorrectsTheLanguageAndOneOfTheSiteLeavesIt() {
        SheetReportResponse site = sheets.report(EMAIL, report(List.of()));

        sheets.report(otherMember("bruno"), new SheetReportRequest(ENGLISH_VARIANT, ADDRESS, "en", "Saga", "Author",
                null, null, List.of()));
        sheets.report(EMAIL, report(List.of()));

        assertThat(single("SELECT language FROM novel_editions WHERE id = :id", site.editionId())).isEqualTo("en");
    }

    @Test
    void tellsWhichPagesAreKnownWithTheFiguresOfTheirWorkUnderTheKeyTheRequestGave() {
        SheetReportResponse saga = sheets.report(EMAIL, report(List.of()));
        SheetReportResponse tale = sheets.report(EMAIL, new SheetReportRequest(SOURCE, "/roman/conte", "fr", "Conte",
                null, null, null, List.of()));
        long bruno = member(entities, "bruno");
        rate(reporterId, saga.novelId(), 4);
        rate(bruno, saga.novelId(), 5);
        follow(reporterId, saga);

        List<SheetLookupResponse> known = sheets.lookup(new SheetLookupRequest(List.of(
                new SheetAddressRequest(SOURCE, ADDRESS), new SheetAddressRequest(VARIANT, ADDRESS),
                new SheetAddressRequest(SOURCE, " /roman/conte "), new SheetAddressRequest(SOURCE, "/roman/inconnu"),
                new SheetAddressRequest("ailleurs", ADDRESS), new SheetAddressRequest(SOURCE, ADDRESS))));

        assertThat(known).containsExactlyInAnyOrder(
                new SheetLookupResponse(SOURCE, ADDRESS, saga.novelId(), saga.editionId(), 4.5, 2, 1),
                new SheetLookupResponse(VARIANT, ADDRESS, saga.novelId(), saga.editionId(), 4.5, 2, 1),
                new SheetLookupResponse(SOURCE, "/roman/conte", tale.novelId(), tale.editionId(), 0, 0, 0));
    }

    @Test
    void tellsTheModulesWhichEditionAndChaptersAReportStoredSoThatTheMembersCopiesLearnTheirIds() {
        SheetReportResponse first = sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"))));
        sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"))));
        SheetReportResponse delta = sheets.report(EMAIL, report(List.of(chapter("1", "One", "1"),
                chapter("2", "Two", "2"))));

        List<SheetStoredEvent> stored = events.stream(SheetStoredEvent.class).toList();

        assertThat(stored).containsExactly(
                new SheetStoredEvent(first.novelId(), first.editionId(), SOURCE, ADDRESS, true,
                        Map.of("/roman/saga/1", first.chapters().getFirst().id())),
                new SheetStoredEvent(first.novelId(), first.editionId(), SOURCE, ADDRESS, false,
                        Map.of("/roman/saga/2", delta.chapters().getLast().id())));
    }

    static SheetReportRequest report(List<SheetChapterRequest> chapters) {
        return new SheetReportRequest(SOURCE, ADDRESS, "fr", "Saga", "Author", null, null, chapters);
    }

    static SheetChapterRequest chapter(String slug, String name, @Nullable String number) {
        return new SheetChapterRequest(ADDRESS + "/" + slug, name, number == null ? null : new BigDecimal(number),
                Instant.parse("2026-12-01T08:00:00Z"));
    }

    static long member(TestEntityManager entities, String pseudo) {
        return ((Number) entities.getEntityManager()
                .createNativeQuery("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                        """)
                .setParameter("pseudo", pseudo)
                .setParameter("email", pseudo + "@example.com")
                .getSingleResult()).longValue();
    }

    private static SheetReportRequest joining(String address, long workId) {
        return new SheetReportRequest(SOURCE, address, "fr", "Saga", null, null, workId, List.of());
    }

    /** Another member, signed in under the email this answers. */
    private String otherMember(String pseudo) {
        long id = member(entities, pseudo);
        String email = pseudo + "@example.com";
        when(directory.requireIdByEmail(email)).thenReturn(id);

        return email;
    }

    /** Chapters of the ordinals from {@code first} to {@code last}. */
    private void fill(SheetReportResponse edition, int first, int last) {
        entities.getEntityManager().createNativeQuery("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, address, created_at)
                SELECT :novel, :edition, n, '', '/roman/saga/' || n, now()
                FROM generate_series(:first, :last) AS n
                """)
                .setParameter("novel", edition.novelId())
                .setParameter("edition", edition.editionId())
                .setParameter("first", first)
                .setParameter("last", last)
                .executeUpdate();
    }

    private void rate(long userId, long novelId, int rating) {
        entities.getEntityManager()
                .createNativeQuery("""
                        INSERT INTO review (user_id, novel_id, rating, created_at, updated_at)
                        VALUES (:userId, :novelId, :rating, now(), now())
                        """)
                .setParameter("userId", userId)
                .setParameter("novelId", novelId)
                .setParameter("rating", rating)
                .executeUpdate();
    }

    private void follow(long userId, SheetReportResponse edition) {
        entities.getEntityManager()
                .createNativeQuery("""
                        INSERT INTO member_novel (user_id, source, address, title, favorite_at, edition_id, seq)
                        SELECT :userId, source, address, 'Followed', now(), id, 1 FROM novel_editions
                        WHERE id = :editionId
                        """)
                .setParameter("userId", userId)
                .setParameter("editionId", edition.editionId())
                .executeUpdate();
    }

    private SheetReportRequest retitled(String title) {
        return new SheetReportRequest(SOURCE, ADDRESS, "fr", title, "Author", null, null, List.of());
    }

    private void reportedAgo(long editionId, Duration age) {
        entities.getEntityManager()
                .createNativeQuery("UPDATE novel_editions SET last_reported_at = now() - make_interval(secs => :age) "
                        + "WHERE id = :id")
                .setParameter("age", age.toSeconds())
                .setParameter("id", editionId)
                .executeUpdate();
        entities.clear();
    }

    /** The edition as the deletion of the account of its reporter leaves it. */
    private void forgetReporter(long editionId) {
        entities.getEntityManager().createNativeQuery("UPDATE novel_editions SET reported_by = NULL WHERE id = :id")
                .setParameter("id", editionId)
                .executeUpdate();
        entities.clear();
    }

    private Object single(String sql, Object id) {
        entities.flush();

        return entities.getEntityManager().createNativeQuery(sql).setParameter("id", id).getSingleResult();
    }

    private List<Object> column(String sql, Object id) {
        entities.flush();
        List<?> values = entities.getEntityManager().createNativeQuery(sql).setParameter("id", id).getResultList();

        return new ArrayList<>(values);
    }

    private List<@Nullable Object> row(String sql, Object id) {
        Object[] values = (Object[]) single(sql, id);

        return Arrays.stream(values).<@Nullable Object>map(SheetServiceTest::plain).toList();
    }

    private static @Nullable Object plain(@Nullable Object value) {
        return value instanceof Number number && !(value instanceof BigDecimal) ? number.longValue() : value;
    }
}
