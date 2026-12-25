package com.novelrealm.module.moderation.action;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;

/** The log of the team. */
@RestController
@RequestMapping("/api/admin/moderation/actions")
class ModerationActionController {

    private final AdminAccessService admins;
    private final ModerationLogService log;
    private final ModerationUndoService undo;

    ModerationActionController(AdminAccessService admins, ModerationLogService log, ModerationUndoService undo) {
        this.admins = admins;
        this.log = log;
        this.undo = undo;
    }

    /** Everything the team did, or with {@code memberId} what it did about this member. */
    @GetMapping
    ModerationActionPageResponse actions(@RequestParam(required = false) @Nullable Long memberId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, Authentication authentication) {
        admins.require(authentication);

        return log.actions(memberId, page, size);
    }

    @PostMapping("/{id}/undo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void undoAction(@PathVariable long id, Authentication authentication) {
        admins.require(authentication);
        undo.undo(id);
    }
}
