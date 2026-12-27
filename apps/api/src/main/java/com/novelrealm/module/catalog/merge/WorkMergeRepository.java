package com.novelrealm.module.catalog.merge;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WorkMergeRepository extends JpaRepository<WorkMergeEntity, Long> {

    @Modifying
    @Query(value = """
            WITH editions AS (UPDATE novel_editions SET reported_by = NULL WHERE reported_by = :user),
                 reports AS (UPDATE chapters SET reported_by = NULL WHERE reported_by = :user)
            UPDATE work_merge SET merged_by = NULL WHERE merged_by = :user
            """, nativeQuery = true)
    void clearAttribution(@Param("user") long userId);

    Optional<WorkMergeEntity> findByAbsorbedNovelId(Long absorbedNovelId);

    // Keep unknown ids as leaves. Dropping the last one would turn a selection into an unrestricted search.
    @Query(value = """
            WITH RECURSIVE chain(novel_id) AS (
                SELECT unnest(CAST(:novelIds AS bigint[]))
                UNION
                SELECT merge.kept_novel_id
                FROM work_merge merge JOIN chain ON merge.absorbed_novel_id = chain.novel_id)
            SELECT novel_id FROM chain
            WHERE NOT EXISTS (SELECT FROM work_merge WHERE absorbed_novel_id = chain.novel_id)
            """, nativeQuery = true)
    List<Long> findCurrentWorks(@Param("novelIds") Long[] novelIds);
}
