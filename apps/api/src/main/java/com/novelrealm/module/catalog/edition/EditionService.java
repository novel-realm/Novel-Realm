package com.novelrealm.module.catalog.edition;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The editions of the works. A work holds the editions of the sources that publish it: the one stored with it, which a
 * member follows it through unless they chose another, then those that merges with other works brought in.
 */
@Service
public class EditionService {

    /** The first key of the advisory locks of the addresses that reports name, "SHET" in ASCII. */
    private static final int ADDRESS_LOCKS = 0x53484554;

    private final EditionRepository editionRepository;

    EditionService(EditionRepository editionRepository) {
        this.editionRepository = editionRepository;
    }

    /** The editions of a work, its own first, then those merges brought in; none for an unknown work. */
    @Transactional(readOnly = true)
    public List<EditionResponse> editionsOf(Long novelId) {
        return editionRepository.findAllOfWork(novelId).stream().map(EditionResponse::from).toList();
    }

    /** The editions of these ids, by id; an id no edition has is left out. */
    @Transactional(readOnly = true)
    public Map<Long, EditionResponse> editionsByIds(Collection<Long> editionIds) {
        return editionRepository.findAllById(editionIds).stream().map(EditionResponse::from)
                .collect(Collectors.toMap(EditionResponse::id, Function.identity()));
    }

    /**
     * The edition of this id.
     *
     * @throws EditionNotFoundException when the edition does not exist
     */
    @Transactional(readOnly = true)
    public EditionResponse requireEdition(Long editionId) {
        return editionRepository.findById(editionId).map(EditionResponse::from)
                .orElseThrow(EditionNotFoundException::new);
    }

    /**
     * The edition a member follows a work through when they name none: the one stored with the work, which stays its
     * default when a merge brings in others.
     *
     * @throws EditionNotFoundException when the work has no edition, as an unknown work has none
     */
    @Transactional(readOnly = true)
    public Long defaultEditionOf(Long novelId) {
        return editionRepository.findAllOfWork(novelId).stream().findFirst().map(EditionEntity::getId)
                .orElseThrow(EditionNotFoundException::new);
    }

    /** Moves every edition of the absorbed work to the kept work, as brought in by a merge now. */
    @Transactional
    public void moveEditions(Long absorbedNovelId, Long keptNovelId) {
        editionRepository.moveToWork(absorbedNovelId, keptNovelId, Instant.now());
    }

    /** The edition at this address of a source family, which a report stored. */
    @Transactional(readOnly = true)
    public Optional<EditionResponse> findAt(SourcePage page) {
        return editionRepository.findBySourceAndAddress(page.source(), page.address()).map(EditionResponse::from);
    }

    /** The editions known among these addresses of source families, with the rating and the readers of their work. */
    @Transactional(readOnly = true)
    public List<KnownEditionProjection> findKnown(Collection<SourcePage> pages) {
        if (pages.isEmpty()) {
            return List.of();
        }

        String[] sources = pages.stream().map(SourcePage::source).toArray(String[]::new);
        String[] addresses = pages.stream().map(SourcePage::address).toArray(String[]::new);

        return editionRepository.findKnown(sources, addresses).stream()
                .map(row -> new KnownEditionProjection(row.getSource(), row.getAddress(), row.getWork(),
                        row.getEdition(), row.getRating(), row.getRatings(), row.getReaders()))
                .toList();
    }

    /**
     * Makes the reports of one address of a source family wait for each other until their transaction ends, the
     * creation of its edition included.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockAddress(SourcePage page) {
        editionRepository.lockAddress(ADDRESS_LOCKS, page.source(), page.address());
    }

    /** The edition of a work created for the sheet a member reported first, which that member's reports maintain. */
    @Transactional(propagation = Propagation.MANDATORY)
    public EditionResponse create(Long novelId, SourceAddress at, Long memberId) {
        return EditionResponse.from(
                editionRepository.save(new EditionEntity(novelId, at.source(), at.address(), at.language(), memberId)));
    }

    /**
     * Keeps the language the language variant of a source publishes a novel in, which the source itself does not know.
     *
     * @throws EditionNotFoundException when the edition does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void correctLanguage(Long editionId, String language) {
        editionRepository.findById(editionId).orElseThrow(EditionNotFoundException::new).correctLanguage(language);
    }

    /**
     * Whether a report of this member may write the fields of the work of an edition, and records the write: only the
     * member who created the edition may, or the first to report it once that member is gone, at most once per
     * {@code interval}, so that a passer-by never rewrites what every member reads and a stream of reports does not
     * rewrite it either.
     *
     * @throws EditionNotFoundException when the edition does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean takeFieldsWrite(Long editionId, Long memberId, Duration interval) {
        return editionRepository.findById(editionId).orElseThrow(EditionNotFoundException::new)
                .takeFieldsWrite(memberId, Instant.now(), interval);
    }

    /**
     * Where a source publishes a novel.
     *
     * @param source   the family key of the source, such as {@code archiveofourown} for every language it publishes in,
     *                 or its fixed name in a repository
     * @param address  the address of the novel at the source, as its sheet is checked
     * @param language the language the source publishes it in
     */
    public record SourceAddress(String source, String address, String language) {

        public SourcePage page() {
            return new SourcePage(source, address);
        }
    }

    /**
     * The page of a novel at a source, which names an edition.
     *
     * @param source  the family key of the source, such as {@code chikari}, or its fixed name in a repository
     * @param address the address of the novel at the source
     */
    public record SourcePage(String source, String address) {}
}
