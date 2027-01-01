package com.novelrealm.module.sync.validation;

import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;
import com.novelrealm.platform.web.ApiException;

/**
 * The check of the cover a snapshot names: a path of the novel's site, or an address on a host its source serves its
 * covers from, by {@link SiteAddressValidator#coverOnSite}, the rule of the sheets too. Any other cover is left out, as
 * is the cover of a key the index does not list or while the index is unread, so that a member's shelf never makes
 * another member's app fetch an arbitrary address. A source of a repository serves its covers from any host, in https.
 */
@Component
class SyncCoverValidator {

    private final ExtensionIndexService extensions;

    SyncCoverValidator(ExtensionIndexService extensions) {
        this.extensions = extensions;
    }

    /** The cover, when its source may name it; any other is left out. */
    @Nullable String onSource(String source, @Nullable String cover) {
        if (SourceKeyValidator.isOfRepository(source)) {
            return SiteAddressValidator.secureCover(cover);
        }

        if (cover == null || cover.length() > SiteAddressValidator.MAX_COVER_LENGTH) {
            return null;
        }

        if (SiteAddressValidator.isSitePath(cover)) {
            return cover;
        }

        return siteOf(source).map(site -> SiteAddressValidator.coverOnSite(site, cover)).orElse(null);
    }

    private Optional<ExtensionSiteResponse> siteOf(String source) {
        try {
            return Optional.of(extensions.requireSite(source));
        } catch (ApiException unknownOrUnread) {
            return Optional.empty();
        }
    }
}
