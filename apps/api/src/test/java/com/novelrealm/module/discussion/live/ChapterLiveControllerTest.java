package com.novelrealm.module.discussion.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.stream.EventStreamService;

/**
 * The live stream of a chapter through the security chain, the async dispatch that ends it included, with the threads
 * of the streams replaced by the calling thread. {@code SecurityConfigTest} proves the same dispatch with a real token,
 * from the header and from the cookie.
 */
@WebMvcTest(ChapterLiveController.class)
@Import({
    SecurityConfig.class,
    EventStreamService.class,
    ChapterLiveService.class,
    ChapterLiveListener.class,
    ChapterLiveControllerTest.CallingThread.class
})

class ChapterLiveControllerTest {

    private static final long CHAPTER_ID = 4L;
    private static final long OTHER_CHAPTER_ID = 5L;
    private static final String EMAIL = "alice@example.com";
    private static final long USER_ID = 7L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ChapterLiveListener listener;

    @Autowired
    private EventStreamService streams;

    @MockitoBean
    private ChapterLookupService chapterCatalog;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @MockitoBean
    private UserDirectoryService userDirectory;

    @BeforeEach
    void publish() {
        when(chapterCatalog.exists(CHAPTER_ID)).thenReturn(true);
        when(chapterCatalog.exists(OTHER_CHAPTER_ID)).thenReturn(true);
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(USER_ID);
    }

    @Test
    void anAnonymousCallIsUnauthorized() throws Exception {
        MvcResult result = mvc.perform(live(CHAPTER_ID)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(result.getRequest().isAsyncStarted()).isFalse();
    }

    @Test
    void aChapterThatDoesNotExistHasNoStream() throws Exception {
        MvcResult result = mvc.perform(live(99L).with(user(EMAIL))).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(result.getRequest().isAsyncStarted()).isFalse();
    }

    @Test
    void theReaderOfAChapterHearsOfEachChangeOfItsDiscussionAndOfNoOtherChapter() throws Exception {
        MvcResult chapter = open(live(CHAPTER_ID).with(user(EMAIL)));
        MvcResult otherChapter = open(live(OTHER_CHAPTER_ID).with(user(EMAIL)));

        listener.onChanged(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT, 2));
        listener.onChanged(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT, null));
        streams.close(ChapterLiveService.topicOf(CHAPTER_ID));
        streams.close(ChapterLiveService.topicOf(OTHER_CHAPTER_ID));

        MvcResult ended = mvc.perform(asyncDispatch(chapter)).andReturn();

        assertThat(ended.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(ended.getResponse().getContentAsString()).isEqualTo("""
                :ping

                event:discussion
                data: {"chapterId":4,"kind":"PASSAGE_COMMENT","blockIndex":2}

                event:discussion
                data: {"chapterId":4,"kind":"CHAPTER_COMMENT","blockIndex":null}

                """);
        assertThat(mvc.perform(asyncDispatch(otherChapter)).andReturn().getResponse().getContentAsString())
                .isEqualTo(":ping\n\n");
    }

    @Test
    void aDeviceFollowsAChapterWithItsOpenStreamOnly() throws Exception {
        streams.openMember(USER_ID, "phone", "messaging:" + USER_ID);

        assertThat(follow("PUT", CHAPTER_ID, "tablet").getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(follow("PUT", CHAPTER_ID, "phone").getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
        assertThat(follow("PUT", 99L, "phone").getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(follow("DELETE", CHAPTER_ID, "phone").getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
        assertThat(mvc.perform(request(HttpMethod.PUT, "/api/chapters/{chapterId}/live?device=phone", CHAPTER_ID))
                .andReturn().getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());

        streams.close("messaging:" + USER_ID);
    }

    @Test
    void theStreamIsNeitherCachedNorBufferedOnTheWay() throws Exception {
        MvcResult stream = open(live(CHAPTER_ID).with(user(EMAIL)));

        assertThat(stream.getResponse().getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
        assertThat(stream.getResponse().getHeader("X-Accel-Buffering")).isEqualTo("no");
        assertThat(stream.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-cache");

        streams.close(ChapterLiveService.topicOf(CHAPTER_ID));
        mvc.perform(asyncDispatch(stream));
    }

    private static MockHttpServletRequestBuilder live(long chapterId) {
        return get("/api/chapters/{chapterId}/live", chapterId).accept(MediaType.TEXT_EVENT_STREAM);
    }

    private MockHttpServletResponse follow(String method, long chapterId, String device) throws Exception {
        return mvc.perform(request(HttpMethod.valueOf(method), "/api/chapters/{chapterId}/live", chapterId)
                .param("device", device).with(user(EMAIL)).with(csrf())).andReturn().getResponse();
    }

    private MvcResult open(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult stream = mvc.perform(request).andReturn();

        assertThat(stream.getRequest().isAsyncStarted()).isTrue();

        return stream;
    }

    @TestConfiguration
    static class CallingThread {

        @Bean(name = EventStreamService.EXECUTOR)
        Executor eventStreamExecutor() {
            return Runnable::run;
        }
    }
}
