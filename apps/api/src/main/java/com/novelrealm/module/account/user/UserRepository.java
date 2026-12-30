package com.novelrealm.module.account.user;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /** The unique index of the pseudos in db/, which leaves the deleted accounts out. */
    String PSEUDO_INDEX = "users_pseudo_lower_key";

    @Query(value = "SELECT id FROM users WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    @Nullable Long lockIdentity(@Param("id") Long id);

    @Query(value = "SELECT id FROM users WHERE id = :id AND deleted_at IS NULL FOR NO KEY UPDATE", nativeQuery = true)
    @Nullable Long lockWriter(@Param("id") Long id);

    @Query(value = "SELECT id FROM users WHERE lower(email) = lower(:email) FOR NO KEY UPDATE", nativeQuery = true)
    Optional<Long> lockWriterByEmail(@Param("email") String email);

    /**
     * Serialize departures before taking the row lock. Two private members can follow each other, so each would
     * otherwise need a key share on the row the other locked. FOR UPDATE also waits for pending mentions.
     */
    @Query(value = """
            WITH gate AS MATERIALIZED (SELECT pg_advisory_xact_lock(hashtextextended('account deletion', 0)))
            SELECT u.id FROM gate CROSS JOIN users u WHERE lower(u.email) = lower(:email) FOR UPDATE OF u
            """, nativeQuery = true)
    Optional<Long> lockForDeletion(@Param("email") String email);

    @Query(value = "SELECT id FROM users WHERE id IN (:ids) ORDER BY id FOR KEY SHARE", nativeQuery = true)
    List<Long> lockMentionTargets(@Param("ids") Collection<Long> ids);

    @Query("SELECT u FROM UserEntity u WHERE lower(u.email) = lower(:email)")
    Optional<UserEntity> findByEmail(String email);

    /** Read on every authenticated request, hence the one column rather than the whole account. */
    @Query("SELECT u.sessionsValidFrom FROM UserEntity u WHERE lower(u.email) = lower(:email)")
    Optional<Instant> findSessionsValidFromByEmail(String email);

    default boolean existsByEmail(String email) {
        return findByEmail(email).isPresent();
    }

    /** Whether a member goes by this pseudo, compared as {@link #PSEUDO_INDEX} does: two members never share one. */
    @Query("SELECT count(u) > 0 FROM UserEntity u WHERE lower(u.pseudo) = lower(:pseudo)")
    boolean existsByPseudoIgnoreCase(String pseudo);

    /** Whether a member other than {@code id} goes by this pseudo, whatever its case. */
    @Query("SELECT count(u) > 0 FROM UserEntity u WHERE lower(u.pseudo) = lower(:pseudo) AND u.id <> :id")
    boolean existsByPseudoIgnoreCaseAndIdNot(String pseudo, Long id);

    /** Whether the index refused this write: another member took the pseudo after the check found it free. */
    static boolean pseudoTaken(DataIntegrityViolationException refused) {
        return refused.getCause() instanceof ConstraintViolationException violation
                && PSEUDO_INDEX.equals(violation.getConstraintName());
    }

    @Query(value = """
            SELECT u.* FROM users u JOIN users v ON lower(v.email) = lower(:email)
            WHERE u.id = :id AND u.deleted_at IS NULL AND social_can_visit(v.id, u.id)
            """, nativeQuery = true)
    Optional<UserEntity> visibleProfile(String email, Long id);

    @Query(value = """
            SELECT u.* FROM users u WHERE u.id IN (:ids) AND u.deleted_at IS NULL AND NOT social_hidden(:viewer, u.id)
            """, nativeQuery = true)
    List<UserEntity> visibleMentions(Collection<Long> ids, @Nullable Long viewer);

    @Query(value = """
            SELECT u.* FROM users u WHERE u.id IN (:ids) AND u.deleted_at IS NULL AND NOT social_blocked(:viewer, u.id)
            """, nativeQuery = true)
    List<UserEntity> visibleDirectMentions(Collection<Long> ids, long viewer);

    /** The members {@code social_hidden(:viewer, member)} holds for, read once rather than per row of a discussion. */
    @Query(value = "SELECT DISTINCT member_id FROM social_restrictions_for(:viewer)", nativeQuery = true)
    List<Long> hiddenFrom(@Param("viewer") Long viewer);

    /** The targets of a kind {@code reader} reported, reviewed or not. */
    @Query(value = "SELECT target_id FROM social_report WHERE reporter_id = :reader AND kind = :kind", nativeQuery = true)
    List<Long> reportedBy(@Param("reader") Long reader, @Param("kind") String kind);

    default List<UserEntity> findMentionCandidates(String query, List<Long> closestFirst, Long excludedId, int limit) {
        return searchByPseudo(query.strip(), closestFirst.toArray(Long[]::new), excludedId, limit, true);
    }

    default List<UserEntity> findMembers(String query, Long excludedId, int limit) {
        return searchByPseudo(query.strip(), new Long[0], excludedId, limit, false);
    }

    /** Clients highlight matches using the same canonical decomposition and combining-mark removal. */
    @Query(value = """
            SELECT u.* FROM users u
            CROSS JOIN LATERAL (SELECT search_plain(u.pseudo) AS plain OFFSET 0) p
            CROSS JOIN LATERAL (
                SELECT lower(p.plain) AS name,
                       ' ' || lower(regexp_replace(regexp_replace(p.plain, '([a-z0-9])([A-Z])', '\\1 \\2', 'g'),
                                                   '\\W+|_+', ' ', 'g')) AS words,
                       search_fold(:pattern) AS query,
                       array_position(CAST(:closest AS bigint[]), u.id) AS closeness) f
            WHERE u.id <> :excludedId AND u.deleted_at IS NULL
              AND u.id NOT IN (SELECT member_id FROM social_restrictions_for(:excludedId) WHERE :mentioning OR blocked)
              AND CASE WHEN f.query = '' THEN f.closeness IS NOT NULL
                       ELSE strpos(f.name, f.query) > 0 END
            ORDER BY CASE WHEN starts_with(f.name, f.query) THEN 0
                          WHEN strpos(f.words, ' ' || f.query) > 0 THEN 1
                          ELSE 2 END,
                     f.closeness NULLS LAST,
                     f.name,
                     u.id
            LIMIT :limit
            """, nativeQuery = true)
    List<UserEntity> searchByPseudo(
            @Param("pattern") String pattern,
            @Param("closest") Long[] closestFirst,
            @Param("excludedId") Long excludedId,
            @Param("limit") int limit,
            @Param("mentioning") boolean mentioning);

    /**
     * Files still needed by messages and publications, including private posts and those a moderator may restore. The
     * photo behind a print served its author alone, unlike the one Android 1.15 draws on.
     */
    @Query(value = """
            SELECT url FROM social_media WHERE owner_id = :owner AND post_id IS NOT NULL
            UNION
            SELECT file.url FROM quote_print q
            CROSS JOIN LATERAL unnest(ARRAY[q.image_url, q.design_photo]) AS file(url)
            WHERE q.owner_id = :owner AND file.url IS NOT NULL
                AND (EXISTS (SELECT FROM social_post WHERE print_id = q.id)
                    OR EXISTS (SELECT FROM dm_message WHERE print_id = q.id))
            """, nativeQuery = true)
    List<String> publishedFiles(@Param("owner") Long owner);
}
