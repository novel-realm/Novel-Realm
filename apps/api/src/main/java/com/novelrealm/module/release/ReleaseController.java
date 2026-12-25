package com.novelrealm.module.release;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The latest published app for this deployment. An app too old to sign in must still learn that it has to update.
 */
@RestController
@RequestMapping("/api/releases")
class ReleaseController {

    private final ReleaseService releases;

    ReleaseController(ReleaseService releases) {
        this.releases = releases;
    }

    @GetMapping("/latest")
    ResponseEntity<LatestReleaseResponse> latest() {
        return ResponseEntity.ok(releases.latest());
    }
}
