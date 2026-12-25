package com.novelrealm.module.release;

import org.springframework.stereotype.Service;

/** Tells which release of the app this deployment offers, and the oldest one it still serves. */
@Service
public class ReleaseService {

    private final ReleaseProperties properties;

    ReleaseService(ReleaseProperties properties) {
        this.properties = properties;
    }

    public LatestReleaseResponse latest() {
        String version = (properties.appVersion().isBlank() ? properties.version() : properties.appVersion()).strip();

        if (version.isEmpty()) {
            return new LatestReleaseResponse(null, null, null, null);
        }

        String releases = "https://github.com/" + properties.repository() + "/releases";
        String minimumVersion = properties.minimumVersion().strip();

        return new LatestReleaseResponse(
                version,
                releases + "/download/v" + version + "/novel-realm-" + version + ".apk",
                releases + "/tag/v" + version,
                minimumVersion.isEmpty() ? null : minimumVersion);
    }
}
