package com.novelrealm.module.passage.quote;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.passage.anchor.QuoteAnchorService;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(QuoteController.class)
@Import(SecurityConfig.class)
abstract class QuoteControllerFixtureTest {

    static final String EMAIL = "reader@example.com";
    static final QuoteResponse QUOTE = new QuoteResponse(
            9L, "She drew her blade.", 7L, "Blades", null, 4L, 2, "The duel", Instant.parse("2026-12-01T00:00:00Z"), null,
            null, "Iris Vey", true, null, null, null);
    static final String QUOTE_JSON = """
            {"id": 9, "quotedText": "She drew her blade.", "novelId": 7, "novelTitle": "Blades",
             "novelCoverUrl": null, "chapterId": 4, "chapterNumber": 2, "chapterTitle": "The duel",
             "createdAt": "2026-12-01T00:00:00Z", "publishedPostId": null, "card": null, "novelAuthor": "Iris Vey",
             "spoiler": true, "novelRef": null, "chapterRef": null}
            """;

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    QuoteService quoteService;

    @MockitoBean
    QuoteAnchorService anchors;

    @MockitoBean
    QuoteChangeService changes;

    @MockitoBean
    QuoteCollectionService collectionService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;
}
