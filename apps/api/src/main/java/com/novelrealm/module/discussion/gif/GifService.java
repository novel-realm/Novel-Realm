package com.novelrealm.module.discussion.gif;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.JsonNode;

import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.OutboundClient;

/**
 * The GIF search, proxied to KLIPY so that the API key never leaves the server. Without a key the feature is off: the
 * app asks {@link #isAvailable()} and hides its GIF button. Each GIF is served in the small size, about 220 pixels
 * wide, with a still JPEG of it that the app shows until the reader asks for the animation.
 */
@Service
class GifService {

    private static final Logger log = LoggerFactory.getLogger(GifService.class);

    /** KLIPY accepts 8 to 50 results per page. */
    private static final int MIN_PAGE_SIZE = 8;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int FIRST_PAGE = 1;

    private static final String SEARCH_ENDPOINT = "search";
    private static final String TRENDING_ENDPOINT = "trending";

    /** Without this filter KLIPY answers twenty URLs per result in every format and size, for the two used. */
    private static final String FORMATS = "gif,jpg";
    private static final String CONTENT_FILTER = "medium";
    private static final String GIF_TYPE = "gif";
    private static final String END_OF_RESULTS = "";

    /** The search is a nicety: a provider that stops answering must not hold a request thread. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(8);

    private final RestClient restClient;
    private final String apiKey;

    GifService(
            @Value("${app.klipy.api-key}") String apiKey,
            @Value("${app.klipy.base-url}") String baseUrl) {
        this.restClient = OutboundClient.within(CONNECT_TIMEOUT, READ_TIMEOUT).baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.strip();
    }

    boolean isAvailable() {
        return !apiKey.isEmpty();
    }

    /** @param cursor the {@code next} of the previous page, or null for the first page */
    GifPageResponse search(String query, int limit, @Nullable String cursor) {
        return fetch(new KlipyRequest(SEARCH_ENDPOINT, query, limit, pageOf(cursor)));
    }

    /** The GIF of the moment, which the picker shows before the reader types. */
    GifPageResponse featured(int limit, @Nullable String cursor) {
        return fetch(new KlipyRequest(TRENDING_ENDPOINT, null, limit, pageOf(cursor)));
    }

    private GifPageResponse fetch(KlipyRequest request) {
        if (!isAvailable()) {
            throw new ApiException(DiscussionErrorKind.GIFS_DISABLED);
        }

        JsonNode data = requestData(request);
        List<GifResponse> results = new ArrayList<>();

        for (JsonNode item : data.path("data")) {
            gifOf(item).ifPresent(results::add);
        }

        // KLIPY pages by number; the client keeps the opaque cursor it had, the next number as a string.
        String next = data.path("has_next").asBoolean(false) ? String.valueOf(request.page() + 1) : END_OF_RESULTS;

        return new GifPageResponse(results, next);
    }

    private JsonNode requestData(KlipyRequest request) {
        JsonNode root;

        try {
            root = restClient.get()
                    .uri(builder -> request.toUri(builder, apiKey))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException refused) {
            log.warn("KLIPY refused a search: {}", refused.getStatusCode());

            throw new ApiException(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE);
        } catch (RestClientException unreachable) {
            // Its message holds the address of the request, and the address holds the API key.
            log.warn("KLIPY did not answer a search: {}", unreachable.getClass().getSimpleName());

            throw new ApiException(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE);
        }

        if (root == null || !root.path("result").asBoolean(false)) {
            log.warn("KLIPY answered a search without a result");

            throw new ApiException(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE);
        }

        return root.path("data");
    }

    // An advertising result has another shape and no place in a reading thread; a result without the small size is
    // unusable. Without a still JPEG, the app shows the first frame of the animated GIF.
    private static Optional<GifResponse> gifOf(JsonNode item) {
        if (!GIF_TYPE.equals(item.path("type").asString(GIF_TYPE))) {
            return Optional.empty();
        }

        JsonNode small = item.path("file").path("sm");
        JsonNode animated = small.path("gif");
        String url = animated.path("url").asString("");

        if (url.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new GifResponse(
                item.path("slug").asString(item.path("id").asString("")),
                url,
                small.path("jpg").path("url").asString(url),
                animated.path("width").asInt(0),
                animated.path("height").asInt(0)));
    }

    /** A cursor that is not a page number, tampered or from another version, starts over rather than fails. */
    private static int pageOf(@Nullable String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return FIRST_PAGE;
        }

        try {
            return Math.max(FIRST_PAGE, Integer.parseInt(cursor.strip()));
        } catch (NumberFormatException notAPage) {
            return FIRST_PAGE;
        }
    }

    private record KlipyRequest(String endpoint, @Nullable String query, int limit, int page) {

        // KLIPY takes the API key in the path, not as a parameter.
        URI toUri(UriBuilder builder, String apiKey) {
            builder.path("/{key}/gifs/" + endpoint)
                    .queryParam("page", page)
                    .queryParam("per_page", Math.clamp(limit, MIN_PAGE_SIZE, MAX_PAGE_SIZE))
                    .queryParam("format_filter", FORMATS)
                    .queryParam("content_filter", CONTENT_FILTER)
                    .queryParam("locale", Locale.FRENCH.getLanguage().equals(LocaleContextHolder.getLocale().getLanguage())
                            ? "fr_FR" : "en_US");
            if (query != null && !query.isBlank()) {
                builder.queryParam("q", query.strip());
            }

            return builder.build(apiKey);
        }
    }
}
