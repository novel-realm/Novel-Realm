package com.novelrealm.module.catalog.extension;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The one rule of the address of a novel or a chapter at its source, which the sheets and the sync both apply, so that
 * one page never has two names. At a site of the index it is a path from the root of the site, as the app stores it. The
 * app reads it after the root of the site, as Mihon's sources do: one that does not start with a single slash, or holds
 * a control character, could lead it to another host, as {@code @evil.example/x} after {@code https://site} does. At a
 * source of a repository it is whatever text the extension gives, such as {@code 123} or a whole address, which that
 * extension alone reads.
 *
 * <p>The cover of a novel follows one rule too: at a site of the index {@link #coverOnSite}, so that the cover a member's
 * report or sync names never makes another member's app fetch an arbitrary address, and at a source of a repository,
 * whose hosts the server does not know, {@link #secureCover}.
 */
public final class SiteAddressValidator {

    /** The longest address the catalogue and the members' rows hold. */
    public static final int MAX_LENGTH = 512;

    /** The longest address of a cover the catalogue and the members' rows hold. */
    public static final int MAX_COVER_LENGTH = 500;

    /** The form of the address of a cover every member's app may fetch. */
    public static final String SECURE_ADDRESS = "^https://\\S+$";

    private static final Pattern SECURE_COVER = Pattern.compile(SECURE_ADDRESS);

    /** One slash, then anything but a second slash or a backslash, and no control character. */
    private static final Pattern SITE_PATH = Pattern.compile("^/(?![/\\\\])\\P{Cntrl}*$");

    /** One line of text: no control character, and neither of the line separators Unicode adds to them. */
    private static final Pattern ONE_LINE = Pattern.compile("^[^\\p{Cc}\\u2028\\u2029]+$");

    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

    private SiteAddressValidator() {
    }

    /** Whether this source may name a novel or a chapter by this address, no longer than the rows hold. */
    public static boolean isAddressAt(String source, @Nullable String address) {
        return address != null && address.length() <= MAX_LENGTH && isAddressOfAnyLengthAt(source, address);
    }

    /** The rule of {@link #isAddressAt} but its length, for a row that sets another bound. */
    public static boolean isAddressOfAnyLengthAt(String source, String address) {
        return SourceKeyValidator.isOfRepository(source)
                ? !address.isBlank() && ONE_LINE.matcher(address).matches()
                : SITE_PATH.matcher(address).matches();
    }

    /** Whether the address is a path from the root of a site of the index, no longer than the rows hold. */
    public static boolean isSitePath(@Nullable String address) {
        return address != null && address.length() <= MAX_LENGTH && SITE_PATH.matcher(address).matches();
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

    /** The cover when it is an https address no longer than the rows hold; null otherwise. */
    public static @Nullable String secureCover(@Nullable String cover) {
        return cover != null && cover.length() <= MAX_COVER_LENGTH && SECURE_COVER.matcher(cover).matches()
                ? cover
                : null;
    }
}
