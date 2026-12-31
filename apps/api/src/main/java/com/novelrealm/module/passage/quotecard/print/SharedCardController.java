package com.novelrealm.module.passage.quotecard.print;

import java.time.Duration;
import java.util.UUID;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Serve the original JPEG under a public name that keeps the first sender private. */
@Controller
class SharedCardController {

    private final QuotePrintService prints;

    SharedCardController(QuotePrintService prints) {
        this.prints = prints;
    }

    @GetMapping(value = "/uploads/shared-cards/{id}/{token}.jpg", produces = MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<Resource> image(@PathVariable long id, @PathVariable UUID token) {
        return prints.sharedFile(id, token)
                .map(file -> ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .<Resource>body(new FileSystemResource(file)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
