package com.novelrealm.module.social.moderation;

import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.platform.web.CursorPageResponse;

@RestController
@RequestMapping("/api/admin/reports")
class ReportQueueController {

    private final ReportQueueService queue;
    private final AdminAccessService admins;

    ReportQueueController(ReportQueueService queue, AdminAccessService admins) {
        this.queue = queue;
        this.admins = admins;
    }

    @GetMapping
    CursorPageResponse<ReportQueueService.CaseResponse> cases(@RequestParam(required = false) @Nullable String kind,
            @RequestParam(required = false) @Nullable String reason, @RequestParam(defaultValue = "false") boolean reviewed,
            @RequestParam(required = false) @Nullable String cursor, @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        admins.require(auth);

        return queue.cases(kind, reason, reviewed, cursor, limit);
    }

    @GetMapping("/{id}/submissions")
    ResponseEntity<CursorPageResponse<ReportQueueService.SubmissionResponse>> submissions(@PathVariable long id,
            @RequestParam(required = false) @Nullable String cursor, @RequestParam(defaultValue = "20") int limit, Authentication auth) {
        admins.require(auth);

        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(queue.submissions(id, cursor, limit));
    }

    @GetMapping(value = "/submissions/{id}/images/{position}", produces = MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<byte[]> image(@PathVariable long id, @PathVariable int position, Authentication auth) {
        admins.require(auth);

        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(queue.image(id, position));
    }

    @PutMapping("/{id}/reviewed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reviewCase(@PathVariable long id, Authentication auth) {
        admins.require(auth);
        queue.review(id);
    }
}
