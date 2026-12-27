package com.novelrealm.platform.stream;

import java.util.List;
import java.util.ResourceBundle;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Android 1.13 uses a bare OkHttp agent. Its inbox and push parser know only these wire values, and it draws a marked
 * comment, review or message as if it bore no mark.
 */
public enum InboxClient {
    CURRENT, CLASSIC;

    public static final List<String> CLASSIC_KINDS = List.of(
            "COMMENT_REPLY", "MENTION", "REACTION", "POST_REPLY", "POST_LIKE", "DM_REACTION", "DM_ACCEPTED",
            "NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_ACCEPTED");

    private static final Pattern CLASSIC_VERSION = Pattern.compile("v?1\\.(?:[0-9]|1[0-3])(?:\\D.*)?");

    public static InboxClient from(HttpServletRequest request) {
        String agent = request.getHeader(HttpHeaders.USER_AGENT);

        return agent != null && agent.startsWith("okhttp/") && !"2".equals(request.getHeader("X-Inbox"))
                ? CLASSIC : CURRENT;
    }

    /** Whether the client being answered would show openly what another member {@code marked} as a spoiler. */
    public static boolean ignoresMark(boolean marked, boolean mine) {
        return marked && !mine && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                && from(attributes.getRequest()) == CLASSIC;
    }

    /** What such a client gets in place of the words, in the language of the request. */
    public static String spoilerLine() {
        return ResourceBundle.getBundle("i18n.platform.spoiler", LocaleContextHolder.getLocale()).getString("spoiler");
    }

    public static boolean supportsPush(@Nullable String appVersion, String kind) {
        return CLASSIC_KINDS.contains(kind) || kind.equals("DIRECT_MESSAGE") || kind.equals("DM_REQUEST")
                || (appVersion != null && !appVersion.isBlank() && !CLASSIC_VERSION.matcher(appVersion).matches());
    }

    public String topic(long member) {
        return "notifications:" + name() + ":" + member;
    }
}
