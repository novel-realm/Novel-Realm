package com.novelrealm.module.notification.push;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.google.auth.oauth2.GoogleCredentials;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;

/**
 * Sends a message through the HTTP v1 API of FCM: one POST per device, with the OAuth token of the service account,
 * which the library renews before it expires. Transient failures are distinguished from invalid payloads for retry.
 */
class FcmPushAdapter implements PushPort {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private static final Logger log = LoggerFactory.getLogger(FcmPushAdapter.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final String SEND_PATH = "/v1/projects/{projectId}/messages:send";

    // The error codes of FCM, in error.details[] of its answer, beside the entry of type FCM_ERROR_TYPE.
    private static final String FCM_ERROR_TYPE = "type.googleapis.com/google.firebase.fcm.v1.FcmError";
    private static final String UNREGISTERED = "UNREGISTERED";
    private static final String INVALID_ARGUMENT = "INVALID_ARGUMENT";
    private static final String SENDER_ID_MISMATCH = "SENDER_ID_MISMATCH";
    private static final String NOT_A_TOKEN = "registration token is not a valid";

    private final RestClient restClient;
    private final GoogleCredentials credentials;
    private final String projectId;

    FcmPushAdapter(String endpoint, GoogleCredentials credentials, String projectId) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(READ_TIMEOUT);

        this.restClient = RestClient.builder().baseUrl(endpoint).requestFactory(requestFactory).build();
        this.credentials = credentials;
        this.projectId = projectId;
    }

    @Override
    public PushStatus send(PushRequest request) {
        try {
            restClient.post()
                    .uri(SEND_PATH, projectId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", messageOf(request)))
                    .retrieve()
                    .toBodilessEntity();

            return PushStatus.SENT;
        } catch (RestClientResponseException ex) {
            return statusOfRefusal(ex.getStatusCode().value(), ex.getResponseBodyAsString());
        } catch (RestClientException | IOException ex) {
            log.warn("FCM could not be reached: {}", ex.getClass().getSimpleName());

            return PushStatus.TRANSIENT;
        }
    }

    private String accessToken() throws IOException {
        synchronized (credentials) {
            credentials.refreshIfExpired();

            return Objects.requireNonNull(credentials.getAccessToken()).getTokenValue();
        }
    }

    private static Map<String, Object> messageOf(PushRequest request) {
        Map<String, Object> android = new HashMap<>();
        android.put("priority", request.urgent() ? "HIGH" : "NORMAL");

        if (request.collapseKey() != null) {
            android.put("collapse_key", request.collapseKey());
        }

        return Map.of("token", request.token(), "data", request.data(), "android", android);
    }

    /**
     * The token is dead only when FCM says so in its error code: UNREGISTERED, or INVALID_ARGUMENT about the token.
     * Anything else, a bare 404 included, fails this push and keeps the device. SENDER_ID_MISMATCH means that the
     * credentials of the server belong to another Firebase project than the app: every device would answer the same,
     * so none is forgotten.
     */
    static PushStatus statusOfRefusal(int httpStatus, String body) {
        if (httpStatus == 429) {
            return PushStatus.THROTTLED;
        }

        if (httpStatus >= 500 || httpStatus == 408) {
            return PushStatus.TRANSIENT;
        }

        JsonNode error = errorOf(body);
        String message = error.path("message").asString("");
        List<String> codes = new ArrayList<>();

        for (JsonNode detail : error.path("details")) {
            if (FCM_ERROR_TYPE.equals(detail.path("@type").asString(""))) {
                codes.add(detail.path("errorCode").asString(""));
            }
        }

        if (codes.contains(UNREGISTERED) || (codes.contains(INVALID_ARGUMENT) && message.contains(NOT_A_TOKEN))) {
            return PushStatus.TOKEN_GONE;
        }

        if (codes.contains(SENDER_ID_MISMATCH)) {
            log.error("FCM refused a push with SENDER_ID_MISMATCH: FIREBASE_CREDENTIALS_BASE64 is not the key of the"
                    + " Firebase project of the app");

            return PushStatus.FAILED;
        }

        log.warn("FCM refused a push with {} {}", httpStatus, codes);

        return PushStatus.FAILED;
    }

    /** The {@code error} object of an answer of FCM, or a missing node when the body is not one. */
    private static JsonNode errorOf(String body) {
        try {
            return JsonMapper.shared().readTree(body).path("error");
        } catch (JacksonException ex) {
            return MissingNode.getInstance();
        }
    }
}
