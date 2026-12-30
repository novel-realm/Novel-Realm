package com.novelrealm.module.passage.annotation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.platform.web.ApiException;

@Service
public class OwnedQuoteService {

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final PassageAnnotationRepository annotations;
    private final CommunityPolicyService policy;

    public OwnedQuoteService(JdbcClient jdbc, UserDirectoryService directory, PassageAnnotationRepository annotations,
            CommunityPolicyService policy) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.annotations = annotations;
        this.policy = policy;
    }

    /** Look up the quote after locking its owner so a concurrent deletion cannot leave a stale entity. */
    public PassageAnnotationEntity lock(String email, long quoteId) {
        long owner = directory.requireIdByEmail(email);
        directory.lockWriter(owner);

        return own(owner, quoteId);
    }

    public PassageAnnotationEntity own(String email, long quoteId) {
        return own(directory.requireIdByEmail(email), quoteId);
    }

    public PassageAnnotationEntity own(long owner, long quoteId) {
        return annotations.findById(quoteId)
                .filter(quote -> quote.getKind() == PassageAnnotationKind.QUOTE && quote.getUserId() == owner)
                .orElseThrow(() -> new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));
    }

    public void recordUpload(long owner) {
        policy.recordCardUpload(owner);
    }

    public void requireChangeable(long owner, long quoteId) {
        if (jdbc.sql("SELECT EXISTS (SELECT FROM social_post WHERE quote_id = ?)").param(quoteId).query(Boolean.class).single()) {
            policy.requireNotSuspended(owner);
        }
    }
}
