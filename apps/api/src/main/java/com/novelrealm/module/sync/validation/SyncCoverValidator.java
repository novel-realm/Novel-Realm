package com.novelrealm.module.sync.validation;

import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.platform.web.ApiException;

/**
 * The check of the cover a snapshot names: a path of the novel's site, or an address on a host its source serves its
 * covers from, by {@link SiteAddressValidator#coverOnSite}, the rule of the sheets too. Any other cover is left out, as
 * is the cover of a source the index does not list or while the index is unread, so that a member's shelf never makes
 * another member's app fetch an arbitrary address.
 */
@Component
class SyncCoverValidator {

    private final ExtensionIndexService extensions;

    SyncCoverValidator(ExtensionIndexService extensions) {
        this.extensions = extensions;
    }

    /** The cover, when it is on a host of its source or a path of its site; any other is left out. */
    @Nullable String onSource(String source, @Nullable String cover) {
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
