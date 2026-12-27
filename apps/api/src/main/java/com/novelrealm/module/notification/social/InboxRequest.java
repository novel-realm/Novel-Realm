package com.novelrealm.module.notification.social;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.Authentication;

import com.novelrealm.platform.stream.InboxClient;

record InboxRequest(String email, InboxClient client) {

    private static final String CLASSIC_FILTER = " AND kind IN ('" + String.join("','", InboxClient.CLASSIC_KINDS) + "')";

    static InboxRequest from(Authentication auth, HttpServletRequest request) {
        return new InboxRequest(auth.getName(), InboxClient.from(request));
    }

    static String filter(InboxClient client) {
        return client == InboxClient.CLASSIC ? CLASSIC_FILTER : "";
    }

    String filter() {
        return filter(client);
    }
}
