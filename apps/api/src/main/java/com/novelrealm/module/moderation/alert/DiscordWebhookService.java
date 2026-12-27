package com.novelrealm.module.moderation.alert;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.platform.web.OutboundClient;

/**
 * Posts in the Discord channel of the team, through the webhook the owner created for it. Without an address the team is
 * told nothing. Whoever knows the address can write in the channel: it is a secret, which no log may hold.
 */
@Service
class DiscordWebhookService {

    private static final Logger log = LoggerFactory.getLogger(DiscordWebhookService.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);
    private static final String USER_AGENT = "NovelRealm";
    private static final Set<String> SCHEMES = Set.of("https", "http");

    /** A message of the server calls nobody by a mention, whatever its words hold. */
    private static final Map<String, List<String>> NO_MENTION = Map.of("parse", List.of());

    private final RestClient restClient = OutboundClient.within(CONNECT_TIMEOUT, READ_TIMEOUT).build();
    private final Optional<URI> webhook;

    DiscordWebhookService(@Value("${app.moderation.discord-webhook}") String webhook) {
        this.webhook = addressOf(webhook.strip());
    }

    /** A mistyped address turns the alerts off and says so, rather than keep the whole API from starting. */
    private static Optional<URI> addressOf(String webhook) {
        if (webhook.isEmpty()) {
            return Optional.empty();
        }

        try {
            URI address = URI.create(webhook);

            if (address.getHost() != null && address.getScheme() != null
                    && SCHEMES.contains(address.getScheme().toLowerCase(Locale.ROOT))) {
                return Optional.of(address);
            }
        } catch (IllegalArgumentException malformed) {
            // Its message holds the address.
        }

        log.error("MODERATION_DISCORD_WEBHOOK is not an address: the team will not be told of the reports");

        return Optional.empty();
    }

    boolean isEnabled() {
        return webhook.isPresent();
    }

    /** @return whether nothing is left to send: Discord took the message, or there is no channel */
    boolean post(String message) {
        return webhook.map(address -> post(address, message)).orElse(true);
    }

    private boolean post(URI address, String message) {
        // Bytes rather than an object, which would leave in chunks: a webhook wants the length of what it receives.
        byte[] body = JsonMapper.shared().writeValueAsBytes(Map.of("content", message, "allowed_mentions", NO_MENTION));

        try {
            restClient.post().uri(address)
                    .header(HttpHeaders.USER_AGENT, USER_AGENT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            return true;
        } catch (RestClientResponseException refused) {
            log.warn("Discord refused an alert of the moderation: {}", refused.getStatusCode());
        } catch (RestClientException | IllegalArgumentException unreachable) {
            // Its message holds the address.
            log.warn("Discord did not answer an alert of the moderation: {}", unreachable.getClass().getSimpleName());
        }

        return false;
    }
}
