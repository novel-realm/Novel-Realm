package com.novelrealm.module.catalog.extension;

import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The one form of what names a source, on the phone and on the server: the key of a site of our index, such as
 * {@code chikari}, or the fixed name of a source of a repository of extensions, {@code <repository>:<id>}, such as
 * {@code lnreader:royalroad}. The index says which keys exist and where their site is; it knows no fixed name, whose
 * novels are checked by their form alone.
 */
public final class SourceKeyValidator {

    /** The longest name of a source the rows hold. */
    public static final int MAX_LENGTH = 200;

    public static final String SOURCE_KEY = "^([a-z0-9-]{1,32}|[a-z0-9._~-]+:[A-Za-z0-9._~%-]+)$";

    private static final Pattern FORM = Pattern.compile(SOURCE_KEY);
    private static final char REPOSITORY_END = ':';

    private SourceKeyValidator() {
    }

    public static boolean isSourceKey(@Nullable String key) {
        return key != null && key.length() <= MAX_LENGTH && FORM.matcher(key).matches();
    }

    /** Whether the source is one of a repository of extensions, which the index does not list. */
    public static boolean isOfRepository(String key) {
        return key.indexOf(REPOSITORY_END) >= 0;
    }
}
