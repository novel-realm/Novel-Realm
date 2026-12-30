package com.novelrealm.module.social.media;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.storage.ImageEncodingService.EncodedImage;

@Service
@Transactional
class SocialMediaService {

    static final String DIRECTORY = "posts";

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommunityPolicyService limits;
    private final FileStorageService storage;

    SocialMediaService(JdbcClient jdbc, SocialAccessService access, CommunityPolicyService limits,
            FileStorageService storage) {
        this.jdbc = jdbc;
        this.access = access;
        this.limits = limits;
        this.storage = storage;
    }

    /** The stored image is a fresh JPEG, whatever the client sent: no metadata, no location, at most 2 048 px. */
    SocialMediaResponse upload(String email, EncodedImage image) {
        long owner = access.viewer(email);
        access.lockMembers(owner, owner);
        limits.record(owner, CommunityPolicyService.Action.IMAGE);

        String url = storage.storeBytes(image.jpeg(), owner, DIRECTORY, "jpg");
        long id = jdbc.sql("""
                INSERT INTO social_media(owner_id, url, width, height, colour) VALUES (?, ?, ?, ?, ?) RETURNING id
                """).params(owner, url, image.width(), image.height(), image.colour()).query(Long.class).single();

        return new SocialMediaResponse(id, url, image.width(), image.height(), image.colour());
    }
}
