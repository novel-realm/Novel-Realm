package com.novelrealm.platform.web;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** The client the API calls another service with, which must not hold a thread once the service stops answering. */
public final class OutboundClient {

    private OutboundClient() {
    }

    // Built here rather than injected: Spring Boot 4 declares the RestClient.Builder bean in spring-boot-restclient,
    // which the web starter does not bring, and asking for it stopped the whole API from starting.
    public static RestClient.Builder within(Duration connection, Duration answer) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(connection).build());
        requests.setReadTimeout(answer);

        return RestClient.builder().requestFactory(requests);
    }
}
