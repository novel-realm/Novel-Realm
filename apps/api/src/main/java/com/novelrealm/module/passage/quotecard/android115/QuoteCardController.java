package com.novelrealm.module.passage.quotecard.android115;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.platform.storage.FileStorageService;

/** The card of a quote of the signed-in reader: its design, then the photo it draws on. */
@RestController
@RequestMapping("/api/quotes/{quoteId}/card")
class QuoteCardController {

    private final QuoteCardService service;
    private final FileStorageService files;

    QuoteCardController(QuoteCardService service, FileStorageService files) {
        this.service = service;
        this.files = files;
    }

    @PutMapping
    QuoteCardResponse save(@PathVariable Long quoteId, @Valid @RequestBody QuoteCardRequest design,
            Authentication authentication) {
        return service.save(authentication.getName(), quoteId, design);
    }

    @PutMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    QuoteCardResponse savePhoto(@PathVariable Long quoteId, @RequestParam("image") MultipartFile image,
            Authentication authentication) {
        return service.savePhoto(authentication.getName(), quoteId, files.readEncodedImage(image, 8));
    }
}
