package com.novelrealm.module.catalog.novel;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.merge.WorkMergeLogService;

@Service
public class NovelCatalogService {

    private final NovelRepository novelRepository;
    private final WorkMergeLogService mergeLog;

    NovelCatalogService(NovelRepository novelRepository, WorkMergeLogService mergeLog) {
        this.novelRepository = novelRepository;
        this.mergeLog = mergeLog;
    }

    /**
     * The novel of this id.
     *
     * @throws NovelNotFoundException when the novel does not exist
     */
    @Transactional(readOnly = true)
    public NovelResponse requireNovel(Long novelId) {
        return NovelResponse.from(novelRepository.require(novelId));
    }

    /**
     * The novel of this id, or the work a merge moved it into: a read by an id a merge absorbed, from an old link or a
     * page opened before the merge, answers the work that holds its editions now, under the id of that work.
     *
     * @throws NovelNotFoundException when neither exists
     */
    @Transactional(readOnly = true)
    public NovelResponse requireCurrentNovel(Long novelId) {
        return novelRepository.findById(novelId)
                .or(() -> novelRepository.findById(mergeLog.currentWorkOf(novelId)))
                .map(NovelResponse::from)
                .orElseThrow(() -> new NovelNotFoundException(novelId));
    }

    /** The novels that exist among these ids, by id: an unknown id has no entry. */
    @Transactional(readOnly = true)
    public Map<Long, NovelResponse> novelsByIds(Collection<Long> novelIds) {
        return novelRepository.findAllById(novelIds).stream()
                .map(NovelResponse::from)
                .collect(Collectors.toUnmodifiableMap(NovelResponse::id, Function.identity()));
    }

    /**
     * Creates the work of a sheet nobody reported yet.
     *
     * @return its id
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long create(String title, String author, @Nullable String coverUrl) {
        return novelRepository.save(new NovelEntity(title, author, coverUrl)).getId();
    }

    /**
     * Writes the fields of a sheet on its work.
     *
     * @return whether any of them changed
     * @throws NovelNotFoundException when the work does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean rewriteFields(Long novelId, String title, String author, @Nullable String coverUrl) {
        return novelRepository.require(novelId).rewrite(title, author, coverUrl);
    }

    /**
     * Locks the works that exist of the two an administrator merges until the merge commits, the lower id first as
     * every merge takes them, so that two merges never wait for each other in a circle.
     *
     * @return the title of the absorbed work, which the log keeps once its row is gone; none when either work does not
     *     exist
     */
    @Transactional
    public Optional<String> lockForMerge(Long keptNovelId, Long absorbedNovelId) {
        Map<Long, NovelEntity> locked = novelRepository.lockAllById(List.of(keptNovelId, absorbedNovelId)).stream()
                .collect(Collectors.toMap(NovelEntity::getId, Function.identity()));
        NovelEntity absorbed = locked.get(absorbedNovelId);

        if (!locked.containsKey(keptNovelId) || absorbed == null) {
            return Optional.empty();
        }

        return Optional.of(absorbed.getTitle());
    }

    /**
     * Pin the work until its contribution is written. If a merge committed while the lock was waiting,
     * the original row disappeared and the next statement sees the new redirect.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Long> lockCurrentWork(Long novelId) {
        Long target = novelId;

        while (novelRepository.lockForContribution(target).isEmpty()) {
            Long current = mergeLog.currentWorkOf(target);

            if (current.equals(target)) {
                return Optional.empty();
            }

            target = current;
        }

        return Optional.of(target);
    }

    /** The work of this id, or the work a merge moved it into, when either still exists. */
    @Transactional(readOnly = true)
    public Optional<Long> currentWorkId(Long novelId) {
        return Optional.of(mergeLog.currentWorkOf(novelId)).filter(novelRepository::existsById);
    }

    /** Resolve a whole filter in one lookup, retaining unknown ids so they still match nothing. */
    @Transactional(readOnly = true)
    public List<Long> currentWorkIds(Collection<Long> novelIds) {
        return mergeLog.currentWorksOf(novelIds);
    }

    @Transactional(readOnly = true)
    public boolean exists(Long novelId) {
        return novelRepository.existsById(novelId);
    }

    /** Once the other modules moved what they held of the absorbed work, its row goes. */
    @Transactional
    public void absorb(Long absorbedNovelId) {
        novelRepository.delete(novelRepository.require(absorbedNovelId));
    }
}
