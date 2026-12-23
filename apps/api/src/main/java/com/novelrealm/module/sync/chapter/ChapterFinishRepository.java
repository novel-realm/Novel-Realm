package com.novelrealm.module.sync.chapter;

import java.util.List;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.novelrealm.module.sync.chapter.MemberChapterRepository.ChapterKey;
import com.novelrealm.module.sync.merge.MemberSyncStateEntity;

/** Every finish of the members' chapters, one row per finish, of which the row of the chapter keeps the last alone. */
interface ChapterFinishRepository extends Repository<MemberSyncStateEntity, Long> {

    /** Adds these finishes of chapters the server holds, one per index of the arrays; one held already stays one. */
    @Modifying
    @Query(value = """
            INSERT INTO member_chapter_finish (member_chapter_id, finished_at)
            SELECT c.id, TIMESTAMPTZ 'epoch' + finish.at_ms * INTERVAL '1 millisecond'
            FROM unnest(CAST(:novels AS bigint[]), CAST(:addresses AS text[]), CAST(:finishes AS bigint[]))
                 AS finish(novel, address, at_ms)
            JOIN member_chapter c ON c.member_novel_id = finish.novel AND c.address = finish.address
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void addRows(@Param("novels") Long[] novelRowIds, @Param("addresses") String[] addresses,
            @Param("finishes") Long[] finishes);

    default void add(List<ChapterFinish> finishes) {
        if (finishes.isEmpty()) {
            return;
        }

        addRows(finishes.stream().map(finish -> finish.chapter().novelRowId()).toArray(Long[]::new),
                finishes.stream().map(finish -> finish.chapter().url()).toArray(String[]::new),
                finishes.stream().map(ChapterFinish::finishedAt).toArray(Long[]::new));
    }

    /** A finish of a chapter, {@code finishedAt} in epoch milliseconds. */
    record ChapterFinish(ChapterKey chapter, long finishedAt) {}
}
