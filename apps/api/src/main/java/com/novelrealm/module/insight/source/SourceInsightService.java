package com.novelrealm.module.insight.source;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricFilterRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricResponse;
import com.novelrealm.module.insight.scope.MetricService;
import com.novelrealm.module.insight.source.SourceInsightListResponse.SourceInsightResponse;

/** Compares the sources over a period. */
@Service
@Transactional(readOnly = true)
class SourceInsightService {

    private static final Comparator<SourceInsightResponse> MOST_READ_FIRST = Comparator
            .comparingLong((SourceInsightResponse source) -> source.readers().total())
            .thenComparingLong(SourceInsightResponse::readingTimeMs)
            .thenComparingLong(SourceInsightResponse::catalogueNovels).reversed();

    private final JdbcClient jdbc;
    private final MetricService metrics;
    private final ExtensionIndexService extensions;

    SourceInsightService(JdbcClient jdbc, MetricService metrics, ExtensionIndexService extensions) {
        this.jdbc = jdbc;
        this.metrics = metrics;
        this.extensions = extensions;
    }

    /**
     * The sources of the index and those of the repositories the members and the catalogue name, or every source they
     * name while the server has never read the index.
     */
    SourceInsightListResponse sources(InsightScopeRequest scope) {
        Map<String, SourceTotals> known = totals(scope).stream()
                .collect(Collectors.toMap(SourceTotals::source, Function.identity(), (one, same) -> one, TreeMap::new));
        Map<String, List<ExtensionSiteResponse>> listed = extensions.sites().stream()
                .collect(Collectors.groupingBy(ExtensionSiteResponse::family, TreeMap::new, Collectors.toList()));

        Set<String> names = new TreeSet<>(listed.isEmpty() ? known.keySet() : listed.keySet());
        known.keySet().stream().filter(SourceKeyValidator::isOfRepository).forEach(names::add);

        List<SourceInsightResponse> sources = names.stream()
                .map(source -> known.getOrDefault(source, SourceTotals.none(source)))
                .map(totals -> totals.under(languages(listed.get(totals.source()), totals),
                        readers(scope, MetricFilterRequest.ofSource(totals.source()))))
                .sorted(MOST_READ_FIRST).toList();

        return new SourceInsightListResponse(scope.period(), readers(scope, MetricFilterRequest.none()).total(), sources);
    }

    private MetricResponse readers(InsightScopeRequest scope, MetricFilterRequest filter) {
        return metrics.metrics(scope, filter, List.of(MetricKind.READERS)).getFirst();
    }

    /** A site of every language names none: the languages of the novels the catalogue holds from it stand for it. */
    private static List<String> languages(@Nullable List<ExtensionSiteResponse> sites, SourceTotals totals) {
        if (sites == null) {
            return totals.languages();
        }

        return List.copyOf(sites.stream().map(ExtensionSiteResponse::language)
                .flatMap(language -> ExtensionSiteResponse.EVERY_LANGUAGE.equals(language)
                        ? totals.languages().stream() : Stream.of(language))
                .collect(Collectors.toCollection(TreeSet::new)));
    }

    private List<SourceTotals> totals(InsightScopeRequest scope) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                WITH read AS (
                    SELECT source, sum(read_ms) AS read_ms, sum(finished) AS finished, count(DISTINCT novel_key) AS novels
                    FROM insight_reading
                    WHERE day BETWEEN :from AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)
                    GROUP BY source
                ), kept AS (
                    SELECT coalesce(e.source, mn.source) AS source, count(*) AS novels
                    FROM member_novel mn JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
                    LEFT JOIN novel_editions e ON e.id = mn.edition_id
                    WHERE mn.favorite_at IS NOT NULL AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                    GROUP BY 1
                ), held AS (
                    SELECT source, array_agg(DISTINCT language ORDER BY language) AS languages,
                        count(DISTINCT novel_id) AS novels, max(created_at) AS last_added_at,
                        count(DISTINCT novel_id) FILTER (WHERE created_at >= now() - INTERVAL '7 days') AS added
                    FROM novel_editions GROUP BY source
                )
                SELECT source, coalesce(held.languages, '{}') AS languages, coalesce(read.read_ms, 0) AS read_ms,
                    coalesce(read.finished, 0) AS finished, coalesce(read.novels, 0) AS novels_read,
                    coalesce(kept.novels, 0) AS library_novels, coalesce(held.novels, 0) AS catalogue_novels,
                    coalesce(held.added, 0) AS added, held.last_added_at
                FROM read FULL JOIN kept USING (source) FULL JOIN held USING (source)
                """).param("from", period.from()).param("to", period.to()).param("team", scope.group().team())
                .query((row, index) -> new SourceTotals(row.getString("source"),
                        List.of((String[]) row.getArray("languages").getArray()), row.getLong("read_ms"),
                        row.getLong("finished"), row.getLong("novels_read"), row.getLong("library_novels"),
                        row.getLong("catalogue_novels"), row.getLong("added"),
                        row.getObject("last_added_at", OffsetDateTime.class))).list();
    }

    private record SourceTotals(String source, List<String> languages, long readingTimeMs, long finishedChapters,
            long novelsRead, long libraryNovels, long catalogueNovels, long addedLastWeek,
            @Nullable OffsetDateTime lastAddedAt) {

        /** A source of the index nobody read from yet. */
        static SourceTotals none(String source) {
            return new SourceTotals(source, List.of(), 0, 0, 0, 0, 0, 0, null);
        }

        SourceInsightResponse under(List<String> published, MetricResponse readers) {
            return new SourceInsightResponse(source, published, readers, readingTimeMs, finishedChapters, novelsRead,
                    libraryNovels, catalogueNovels, addedLastWeek,
                    lastAddedAt == null ? null : lastAddedAt.toInstant());
        }
    }
}
