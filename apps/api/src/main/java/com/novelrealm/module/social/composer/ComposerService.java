package com.novelrealm.module.social.composer;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;

@Service
@Transactional(readOnly = true)
class ComposerService {

    private final SocialAccessService access;
    private final CommunityPolicyService limits;

    ComposerService(SocialAccessService access, CommunityPolicyService limits) {
        this.access = access;
        this.limits = limits;
    }

    ComposerContextResponse context(String email) {
        long viewer = access.viewer(email);

        return new ComposerContextResponse(limits.termsAccepted(viewer), limits.imagesAllowed(viewer), null, null, null);
    }

    @Transactional
    void acceptTerms(String email) {
        long viewer = access.viewer(email);
        access.lockMembers(viewer, viewer);
        limits.accept(viewer);
    }
}
