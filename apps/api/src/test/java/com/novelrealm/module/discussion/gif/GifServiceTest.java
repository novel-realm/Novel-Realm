package com.novelrealm.module.discussion.gif;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.i18n.LocaleContextHolder;

import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.platform.web.ApiException;

@ExtendWith(OutputCaptureExtension.class)
class GifServiceTest {

    private static final String API_KEY = "secret-key";
    private static final int OK = 200;
    private static final int SERVER_ERROR = 500;
    private static final String PAGE = """
            {"result": true, "data": {"has_next": true, "data": [
              {"type": "gif", "slug": "cat-dance", "id": 1,
               "file": {"sm": {"gif": {"url": "https://static.klipy.com/cat.gif", "width": 220, "height": 124},
                               "jpg": {"url": "https://static.klipy.com/cat.jpg"}}}},
              {"type": "ad", "file": {"sm": {"gif": {"url": "https://ads.example/ad.gif"}}}},
              {"type": "gif", "slug": "no-small-size", "file": {"md": {"gif": {"url": "https://static.klipy.com/md.gif"}}}},
              {"slug": "no-still", "file": {"sm": {"gif": {"url": "https://static.klipy.com/still.gif"}}}}
            ]}}
            """;

    private HttpServer server;
    private final List<URI> requests = new ArrayList<>();
    private int status = OK;
    private String body = PAGE;

    @BeforeEach
    void startTheProvider() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::answer);
        server.start();
    }

    @AfterEach
    void stopTheProvider() {
        LocaleContextHolder.resetLocaleContext();
        server.stop(0);
    }

    @Test
    void searchKeepsTheGifsOfTheSmallSizeAndSkipsTheAds() {
        GifPageResponse page = service(API_KEY).search("cat", 24, null);

        assertThat(page.results()).containsExactly(
                new GifResponse("cat-dance", "https://static.klipy.com/cat.gif", "https://static.klipy.com/cat.jpg",
                        220, 124),
                new GifResponse("no-still", "https://static.klipy.com/still.gif",
                        "https://static.klipy.com/still.gif", 0, 0));
        assertThat(page.next()).isEqualTo("2");
    }

    @Test
    void searchSendsTheKeyInThePathAndClampsThePageSize() {
        LocaleContextHolder.setLocale(Locale.FRENCH);
        service(API_KEY).search("  cat  ", 500, "3");

        URI request = requests.getFirst();
        assertThat(request.getPath()).isEqualTo("/" + API_KEY + "/gifs/search");
        assertThat(request.getQuery()).contains("page=3", "per_page=50", "q=cat", "format_filter=gif,jpg",
                "content_filter=medium", "locale=fr_FR");
    }

    @Test
    void featuredAsksForTheTrendingGifsFromTheFirstPageOnATamperedCursor() {
        body = """
                {"result": true, "data": {"has_next": false, "data": []}}
                """;

        LocaleContextHolder.setLocale(Locale.ENGLISH);
        GifPageResponse page = service(API_KEY).featured(1, "not-a-page");

        URI request = requests.getFirst();
        assertThat(request.getPath()).isEqualTo("/" + API_KEY + "/gifs/trending");
        assertThat(request.getQuery()).contains("page=1", "per_page=8", "locale=en_US").doesNotContain("q=");
        assertThat(page.results()).isEmpty();
        assertThat(page.next()).isEmpty();
    }

    @Test
    void withoutKeyTheSearchIsUnavailable() {
        GifService service = service("   ");

        assertThat(service.isAvailable()).isFalse();
        assertThatThrownBy(() -> service.search("cat", 24, null))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.GIFS_DISABLED);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        assertThat(requests).isEmpty();
    }

    @Test
    void aFailingProviderMakesTheSearchUnavailable() {
        status = SERVER_ERROR;

        assertThatThrownBy(() -> service(API_KEY).search("cat", 24, null))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void theLogsSayWhyASearchFailedWithoutTheKeyOfItsAddress(CapturedOutput logs) {
        GifService service = service(API_KEY);
        status = SERVER_ERROR;
        assertThatThrownBy(() -> service.search("cat", 24, null)).isInstanceOf(ApiException.class);

        server.stop(0);
        assertThatThrownBy(() -> service.search("cat", 24, null)).isInstanceOf(ApiException.class);

        assertThat(logs).contains("KLIPY refused a search: 500", "KLIPY did not answer a search: ")
                .doesNotContain(API_KEY);
    }

    @Test
    void aRefusalOfTheProviderMakesTheSearchUnavailable() {
        body = """
                {"result": false}
                """;

        assertThatThrownBy(() -> service(API_KEY).featured(24, null))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    private GifService service(String apiKey) {
        return new GifService(apiKey, "http://localhost:" + server.getAddress().getPort());
    }

    private void answer(HttpExchange exchange) throws IOException {
        requests.add(exchange.getRequestURI());
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
