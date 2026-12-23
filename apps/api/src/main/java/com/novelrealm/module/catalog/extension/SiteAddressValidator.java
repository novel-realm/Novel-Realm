package com.novelrealm.module.catalog.extension;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The one rule of the address of a novel or a chapter at its site, which the sheets and the sync both apply: a path from
 * the root of the site, as the app stores it, so that one page never has two names. The app reads it after the root of
 * the site, as Mihon's sources do: one that does not start with a single slash, or holds a control character, could
 * lead it to another host, as {@code @evil.example/x} after {@code https://site} does. The cover of a novel follows one
 * rule too, {@link #coverOnSite}, so that the cover a member's report or sync names never makes another member's app
 * fetch an arbitrary address.
 */
public final class SiteAddressValidator {

    /** The longest address the catalogue and the members' rows hold. */
    public static final int MAX_LENGTH = 512;

    /** The longest address of a cover the catalogue and the members' rows hold. */
    public static final int MAX_COVER_LENGTH = 500;

    /** One slash, then anything but a second slash or a backslash, and no control character. */
    private static final Pattern SITE_PATH = Pattern.compile("^/(?![/\\\\])\\P{Cntrl}*$");

    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

    private SiteAddressValidator() {
    }

    /** Whether the address is a path from the root of its site, no longer than the rows hold. */
    public static boolean isSitePath(@Nullable String address) {
        return address != null && address.length() <= MAX_LENGTH && isSitePathOfAnyLength(address);
    }

    /** The rule of {@link #isSitePath} but its length, for a row that sets another bound. */
    public static boolean isSitePathOfAnyLength(String address) {
        return SITE_PATH.matcher(address).matches();
    }

    /**
     * The cover when it is a web address on a host the site serves its covers from, as
     * {@link ExtensionSiteResponse#servesCoversFrom} says; null otherwise.
     */
    public static @Nullable String coverOnSite(ExtensionSiteResponse site, @Nullable String cover) {
        if (cover == null) {
            return null;
        }

        try {
            URI address = new URI(cover);
            String scheme = address.getScheme();
            boolean web = scheme != null && WEB_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT));

            return web && address.getHost() != null && site.servesCoversFrom(address.getHost()) ? cover : null;
        } catch (URISyntaxException malformed) {
            return null;
        }
    }
}
