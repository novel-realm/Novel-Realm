package com.novelrealm.module.catalog.extension;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.novelrealm.module.catalog.extension.ExtensionIndexResponse.IndexedSite;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * The sources of the index of the extensions, as the server last read them. The copy is read again once it is
 * {@link #LIFETIME} old, by the request that finds it so: the requests that come meanwhile keep the copy they have,
 * and only the first reading of all makes them wait. A refresh fetches only the site files whose digest changed. When
 * the index cannot be read, the last good copy stays and the reading is tried again {@link #RETRY_AFTER_FAILURE}
 * later; when one site file cannot, the last good copy of that site stays.
 */
public class ExtensionIndexService {

    static final Duration LIFETIME = Duration.ofHours(1);
    static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(ExtensionIndexService.class);

    private final ExtensionIndexClient client;
    private final Clock clock;
    private final ReentrantLock refreshing = new ReentrantLock();
    private volatile IndexCopy copy = new IndexCopy(null, Instant.EPOCH);

    ExtensionIndexService(ExtensionIndexClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
    }

    /**
     * The source of this key.
     *
     * @throws UnknownSourceException when the index does not list it
     * @throws ApiException          {@code SERVICE_UNAVAILABLE} while the server has never read the index
     */
    public ExtensionSiteResponse requireSite(String key) {
        Map<String, KeptSite> sites = currentSites();

        if (sites == null) {
            throw new ApiException(ErrorKind.Platform.SERVICE_UNAVAILABLE);
        }

        return Optional.ofNullable(sites.get(key)).map(KeptSite::site).orElseThrow(UnknownSourceException::new);
    }

    /** Every source of the index, in no order; none while the server has never read it. */
    public List<ExtensionSiteResponse> sites() {
        Map<String, KeptSite> sites = currentSites();

        return sites == null ? List.of() : sites.values().stream().map(KeptSite::site).toList();
    }

    private @Nullable Map<String, KeptSite> currentSites() {
        IndexCopy known = copy;

        if (!isDue(known)) {
            return known.sites();
        }

        if (known.sites() == null) {
            refreshing.lock();
        } else if (!refreshing.tryLock()) {
            return known.sites();
        }

        try {
            if (isDue(copy)) {
                copy = refreshed(copy);
            }

            return copy.sites();
        } finally {
            refreshing.unlock();
        }
    }

    private boolean isDue(IndexCopy known) {
        return !clock.instant().isBefore(known.refreshAt());
    }

    private IndexCopy refreshed(IndexCopy previous) {
        try {
            Map<String, KeptSite> sites = new HashMap<>();

            for (IndexedSite entry : client.readIndex().sites()) {
                siteOf(entry, previous).ifPresent(site -> sites.put(entry.key(), site));
            }

            log.info("Index of the extensions read: {} sources.", sites.size());

            return new IndexCopy(Map.copyOf(sites), clock.instant().plus(LIFETIME));
        } catch (IOException unreadable) {
            log.warn("Index of the extensions unreadable, the last copy kept: {}", unreadable.toString());

            return new IndexCopy(previous.sites(), clock.instant().plus(RETRY_AFTER_FAILURE));
        }
    }

    /** The site of an entry: the copy kept when its digest did not change, else its file, else the copy kept. */
    private Optional<KeptSite> siteOf(IndexedSite entry, IndexCopy previous) {
        Map<String, KeptSite> keptSites = previous.sites();
        KeptSite kept = keptSites == null ? null : keptSites.get(entry.key());
        String digest = entry.sha256();

        if (kept != null && digest != null && digest.equals(kept.sha256())) {
            return Optional.of(kept);
        }

        try {
            return Optional.of(new KeptSite(entry.sha256(), client.readSite(entry)));
        } catch (IOException unreadable) {
            log.warn("Site file of {} unreadable, its last copy kept: {}", entry.key(), unreadable.toString());

            return Optional.ofNullable(kept);
        }
    }

    /** The sources by key, null until the index was read once, and when they are to be read again. */
    private record IndexCopy(@Nullable Map<String, KeptSite> sites, Instant refreshAt) {}

    private record KeptSite(@Nullable String sha256, ExtensionSiteResponse site) {}
}
