package com.novelrealm.module.social.media;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.platform.storage.FileStorageService;

@RestController
@RequestMapping("/api/social/media")
class SocialMediaController {

    static final int MAXIMUM_MEGABYTES = 8;

    private final SocialMediaService media;
    private final FileStorageService files;

    SocialMediaController(SocialMediaService media, FileStorageService files) {
        this.media = media;
        this.files = files;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    SocialMediaResponse upload(@RequestParam("image") MultipartFile image, Authentication auth) {
        return media.upload(auth.getName(), files.readEncodedImage(image, MAXIMUM_MEGABYTES));
    }
}
