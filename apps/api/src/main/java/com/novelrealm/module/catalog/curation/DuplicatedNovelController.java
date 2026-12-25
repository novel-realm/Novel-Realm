package com.novelrealm.module.catalog.curation;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;

/** The works to merge. */
@RestController
@RequestMapping("/api/admin/works/duplicates")
class DuplicatedNovelController {

    private final AdminAccessService admins;
    private final DuplicatedNovelService duplicatedNovelService;

    DuplicatedNovelController(AdminAccessService admins, DuplicatedNovelService duplicatedNovelService) {
        this.admins = admins;
        this.duplicatedNovelService = duplicatedNovelService;
    }

    @GetMapping
    DuplicatedNovelListResponse duplicates(Authentication authentication) {
        admins.require(authentication);

        return duplicatedNovelService.duplicates();
    }
}
