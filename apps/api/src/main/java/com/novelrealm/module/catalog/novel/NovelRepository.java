package com.novelrealm.module.catalog.novel;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NovelRepository extends JpaRepository<NovelEntity, Long> {

    default NovelEntity require(Long novelId) {
        return findById(novelId).orElseThrow(() -> new NovelNotFoundException(novelId));
    }

    /** Writers on different accounts can share this lock. An administrative merge needs both works exclusively. */
    @Query(value = "SELECT id FROM novels WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<Long> lockForContribution(@Param("id") Long id);

    /** The novels of these ids, locked until the transaction ends, the lowest id first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NovelEntity n where n.id in :ids order by n.id")
    List<NovelEntity> lockAllById(@Param("ids") Collection<Long> ids);
}
