package com.novelrealm.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.IOException;
import java.sql.SQLException;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(ApiExceptionHandlerTest.ProbeController.class)
@Import({SecurityConfig.class, ApiExceptionHandlerTest.ProbeController.class})
@ExtendWith(OutputCaptureExtension.class)
class ApiExceptionHandlerTest {

    private static final String PATH = "/api/test-errors";
    private static final String PRIVATE_DETAIL = "private database detail";
    private static final String READER = "reader";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenService tokenService;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                       | Choisissez entre 1 et 50 résultats.
            fr         | Choisissez entre 1 et 50 résultats.
            en         | Choose between 1 and 50 results.
            de         | Choose between 1 and 50 results.
            en-GB,fr;q=0.8 | Choose between 1 and 50 results.
            de,fr-CA;q=0.8,en;q=0.5 | Choisissez entre 1 et 50 résultats.
            de,fr;q=0 | Choose between 1 and 50 results.
            """)
    void theRequestLanguageSelectsTheMessage(@Nullable String language, String expected) {
        var request = get("/size").param("limit", "51");

        if (language != null) {
            request.header(HttpHeaders.ACCEPT_LANGUAGE, language);
        }

        var result = request.exchange();
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"status":400,"code":"PAGE_SIZE_OUT_OF_RANGE","args":{"min":"1","max":"50"},"message":"%s"}
                """.formatted(expected));
        assertThat(result).bodyJson().extractingPath("$.timestamp").asString().isNotBlank();
    }

    @Test
    void validationKeepsTheFieldMapAndEveryViolation() {
        var result = mvc.post().uri(PATH).with(user(READER)).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"label":"","range":"","legacy":""}
                        """).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"status":400,"code":"VALIDATION_FAILED","args":{},"message":"Validation failed",
                 "errors":{"range":"Choose between 2 and 5 results.","legacy":"Le nom est obligatoire."},
                 "violations":[
                   {"field":"label","code":"FIELD_REQUIRED","args":{},"message":"This field is required."},
                   {"field":"label","code":"SIZE_OUT_OF_RANGE","args":{"min":"2","max":"5"}},
                   {"field":"range","code":"PAGE_SIZE_OUT_OF_RANGE","args":{"min":"2","max":"5"}},
                   {"field":"legacy","code":"VALIDATION_FAILED","args":{},"message":"Le nom est obligatoire."}]}
                """);
    }

    @Test
    void aMethodParameterUsesItsConstraintBounds() {
        assertThat(get("/bounded").param("q", "four")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"code":"SIZE_OUT_OF_RANGE","args":{"min":"1","max":"3"},
                         "violations":[{"field":"q","code":"SIZE_OUT_OF_RANGE"}]}
                        """);
    }

    @ParameterizedTest
    @CsvSource({"1,VALUE_TOO_SMALL,3", "12,VALUE_TOO_LARGE,9"})
    void defaultConstraintsUseOnlyTheirDeclaredAttributes(int count, String code, int bound) {
        var result = mvc.post().uri(PATH + "/bounds").with(user(READER)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id":0,"count":%d,"address":"invalid"}
                        """.formatted(count)).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"violations":[{"field":"id","code":"INVALID_ID","args":{}},
                               {"field":"count","code":"%s","args":{"value":"%d"}},
                               {"field":"address","code":"INVALID_FORMAT","args":{}}]}
                """.formatted(code, bound));
    }

    @Test
    void aMissingOrMistypedParameterNamesOnlyTheParameter() {
        assertThat(get("/size")).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"code":"MISSING_PARAMETER","args":{"name":"limit"}}
                """);
        assertThat(get("/size").param("limit", PRIVATE_DETAIL)).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"code":"INVALID_PARAMETER","args":{"name":"limit"}}
                        """);
    }

    @Test
    void anUnreadableBodyAndAnUnsupportedContentTypeHaveDifferentStatuses() {
        assertThat(mvc.post().uri(PATH).with(user(READER)).contentType(MediaType.APPLICATION_JSON).content("{"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.code").isEqualTo("MALFORMED_BODY");
        assertThat(mvc.post().uri(PATH).with(user(READER)).contentType(MediaType.TEXT_PLAIN).content("text"))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE).bodyJson().extractingPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void routingAndNegotiationKeepSpringsStatusesAndHeaders() {
        assertThat(get("/missing")).hasStatus(HttpStatus.NOT_FOUND).bodyJson().extractingPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");
        var method = mvc.delete().uri(PATH).with(user(READER)).exchange();
        assertThat(method).hasStatus(HttpStatus.METHOD_NOT_ALLOWED).bodyJson().extractingPath("$.code").isEqualTo("METHOD_NOT_ALLOWED");
        assertThat(method.getResponse().getHeader(HttpHeaders.ALLOW)).contains("POST");
        assertThat(get("/size").param("limit", "1").accept(MediaType.IMAGE_PNG)).hasStatus(HttpStatus.NOT_ACCEPTABLE)
                .bodyJson().extractingPath("$.code").isEqualTo("RESPONSE_NOT_ACCEPTABLE");
    }

    @ParameterizedTest
    @CsvSource({"upload,400,FILE_TOO_LARGE", "stale,409,STALE_SELECTION", "encoding,400,UNSAFE_CHARACTER",
            "duplicate,500,INTERNAL_ERROR", "internal,500,INTERNAL_ERROR"})
    void failuresHaveTheirStatusAndNeverExposeInternalDetails(String kind, int status, String code) throws Exception {
        var result = get("/failure/" + kind).exchange();

        assertThat(result).hasStatus(status).bodyJson().isLenientlyEqualTo("""
                {"status":%d,"code":"%s","args":{}}
                """.formatted(status, code));
        assertThat(result.getResponse().getContentAsString()).doesNotContain(PRIVATE_DETAIL);
    }

    @Test
    void springSecurityAnswersAuthenticationAndAccessFailures() {
        assertThat(mvc.get().uri(PATH + "/size")).hasStatus(HttpStatus.UNAUTHORIZED).hasBodyTextEqualTo("");
        assertThat(get("/failure/authentication")).hasStatus(HttpStatus.UNAUTHORIZED).hasBodyTextEqualTo("");
        assertThat(get("/failure/denied")).hasStatus(HttpStatus.FORBIDDEN).hasBodyTextEqualTo("");
    }

    @Test
    void bothSpringAndCodedExceptionsKeepTheirOwnHttpDetails() throws Exception {
        var unusual = get("/failure/expectation").exchange();
        assertThat(unusual).hasStatus(HttpStatus.EXPECTATION_FAILED).bodyJson().isLenientlyEqualTo("""
                {"status":417,"code":"HTTP_ERROR","args":{"status":"417"}}
                """);
        assertThat(unusual.getResponse().getContentAsString()).doesNotContain(PRIVATE_DETAIL);

        var throttled = get("/failure/throttle").exchange();
        assertThat(throttled).hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().extractingPath("$.code").isEqualTo("TOO_MANY_REQUESTS");
        assertThat(throttled.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
    }

    @Test
    void aDisconnectedStreamIsLoggedWithoutWritingAnError(CapturedOutput output) {
        assertThat(get("/stream").accept(MediaType.TEXT_EVENT_STREAM)).hasStatusOk().hasBodyTextEqualTo("");
        assertThat(output).contains("committed or disconnected response (AsyncRequestNotUsableException)");
        assertThat(get("/failure/internal").accept(MediaType.TEXT_EVENT_STREAM))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).hasBodyTextEqualTo("");
        assertThat(get("/missing").accept(MediaType.TEXT_EVENT_STREAM)).hasStatus(HttpStatus.NOT_FOUND).hasBodyTextEqualTo("");
    }

    @Test
    void aCommittedResponseKeepsItsStatusAndBytes() {
        assertThat(get("/committed")).hasStatus(HttpStatus.ACCEPTED).hasBodyTextEqualTo("started");
    }

    private MockMvcTester.MockMvcRequestBuilder get(String path) {
        return mvc.get().uri(PATH + path).with(user(READER));
    }

    record Input(@NotBlank @Size(min = 2, max = 5) String label,
            @Size(min = 2, max = 5, message = "{PAGE_SIZE_OUT_OF_RANGE}") String range,
            @NotBlank(message = "Le nom est obligatoire.") String legacy) {}

    record Bounds(@Positive Long id, @Min(3) @Max(9) Integer count, @Email String address) {}

    @RestController
    @TestComponent
    @RequestMapping(PATH)
    static class ProbeController {

        @GetMapping(path = "/size", produces = MediaType.APPLICATION_JSON_VALUE)
        int size(@RequestParam int limit) {
            return CursorPageResponse.limit(limit);
        }

        @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
        void validate(@Valid @RequestBody Input input) {}

        @GetMapping("/bounded")
        String bounded(@RequestParam("q") @Size(min = 1, max = 3) String query) {
            return query;
        }

        @PostMapping("/bounds")
        void bounds(@Valid @RequestBody Bounds bounds) {}

        @GetMapping("/failure/{kind}")
        void failure(@PathVariable String kind) {
            throw switch (kind) {
                case "upload" -> new MaxUploadSizeExceededException(1024);
                case "stale" -> new ApiException(Platform.STALE_SELECTION);
                case "encoding", "duplicate" -> new DataIntegrityViolationException(PRIVATE_DETAIL,
                        new SQLException(PRIVATE_DETAIL, kind.equals("encoding") ? "22021" : "23505"));
                case "authentication" -> new InsufficientAuthenticationException(PRIVATE_DETAIL);
                case "denied" -> new AccessDeniedException(PRIVATE_DETAIL);
                case "expectation" -> new ResponseStatusException(HttpStatus.EXPECTATION_FAILED, PRIVATE_DETAIL);
                case "throttle" -> {
                    var failure = new ApiException(Platform.TOO_MANY_REQUESTS);
                    failure.getHeaders().set(HttpHeaders.RETRY_AFTER, "60");
                    yield failure;
                }
                default -> new IllegalStateException(PRIVATE_DETAIL);
            };
        }

        @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        void stream() throws AsyncRequestNotUsableException {
            throw new AsyncRequestNotUsableException("Client left");
        }

        @GetMapping("/committed")
        void committed(HttpServletResponse response) throws IOException {
            response.setStatus(HttpStatus.ACCEPTED.value());
            response.getWriter().write("started");
            response.flushBuffer();

            throw new IllegalStateException(PRIVATE_DETAIL);
        }
    }
}
