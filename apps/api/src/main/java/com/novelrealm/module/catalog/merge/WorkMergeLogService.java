package com.novelrealm.module.catalog.merge;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The log of the merges of works. An absorbed id names no work of its own any more, but the work its editions went to:
 * the reads of a novel follow it there, so that an old link or a message that shared it still opens the novel.
 */
@Service
public class WorkMergeLogService {

    private final WorkMergeRepository mergeRepository;

    WorkMergeLogService(WorkMergeRepository mergeRepository) {
        this.mergeRepository = mergeRepository;
    }

    /** The work an id names now: the id itself, unless a merge absorbed it, past every later merge. */
    @Transactional(readOnly = true)
    public Long currentWorkOf(Long novelId) {
        return currentWorksOf(List.of(novelId)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<Long> currentWorksOf(Collection<Long> novelIds) {
        return novelIds.isEmpty() ? List.of() : mergeRepository.findCurrentWorks(novelIds.toArray(Long[]::new));
    }

    /** The merge that absorbed this work, if one did. */
    @Transactional(readOnly = true)
    public Optional<WorkMergeResponse> mergeThatAbsorbed(Long novelId) {
        return mergeRepository.findByAbsorbedNovelId(novelId).map(WorkMergeResponse::from);
    }

    @Transactional
    public WorkMergeResponse record(Long keptNovelId, Long absorbedNovelId, String absorbedTitle, Long mergedBy) {
        WorkMergeEntity merge = new WorkMergeEntity(keptNovelId, absorbedNovelId, absorbedTitle, mergedBy);

        return WorkMergeResponse.from(mergeRepository.save(merge));
    }
}
