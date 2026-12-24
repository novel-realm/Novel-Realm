package com.novelrealm.module.sync.chapter;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.novelrealm.module.sync.merge.MemberSyncStateEntity;

/** The time each day added to the reading of the members' novels, of which a chapter keeps its total alone. */
interface ReadingDayRepository extends Repository<MemberSyncStateEntity, Long> {

    /** Adds these times to the days of the novels, one per index of the arrays. */
    @Modifying
    @Query(value = """
            INSERT INTO member_reading_day (member_novel_id, day, read_duration_ms)
            SELECT added.novel, added.day, sum(added.duration)
            FROM unnest(CAST(:novels AS bigint[]), CAST(:days AS date[]), CAST(:durations AS bigint[]))
                 AS added(novel, day, duration)
            GROUP BY added.novel, added.day
            ON CONFLICT (member_novel_id, day) DO UPDATE
            SET read_duration_ms = member_reading_day.read_duration_ms + EXCLUDED.read_duration_ms
            """, nativeQuery = true)
    void addRows(@Param("novels") Long[] novelRowIds, @Param("days") LocalDate[] days,
            @Param("durations") Long[] durations);

    default void add(List<AddedReading> readings) {
        if (readings.isEmpty()) {
            return;
        }

        addRows(readings.stream().map(AddedReading::novelRowId).toArray(Long[]::new),
                readings.stream().map(AddedReading::day).toArray(LocalDate[]::new),
                readings.stream().map(AddedReading::duration).toArray(Long[]::new));
    }

    /** The time read of a novel on a day in UTC, {@code duration} in milliseconds. */
    record AddedReading(long novelRowId, LocalDate day, long duration) {}
}
