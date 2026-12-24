package com.novelrealm.module.passage.quotecard;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface QuoteCardRepository extends JpaRepository<QuoteCardEntity, Long> {

    List<QuoteCardEntity> findAllByQuoteIdIn(Collection<Long> quoteIds);

    /** Read from the table of the social module, which depends on this one. */
    @Query(value = "SELECT EXISTS (SELECT FROM social_post WHERE quote_id = :quoteId)", nativeQuery = true)
    boolean published(@Param("quoteId") long quoteId);
}
