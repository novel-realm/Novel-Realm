package com.novelrealm.module.notification.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.notification.bell.NotificationCreatedEvent;
import com.novelrealm.module.notification.bell.NotificationType;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.stream.EventStreamService;
import com.novelrealm.platform.stream.InboxClient;

/**
 * The stream of the bell through the security chain, the async dispatch that ends it included, with the threads of the
 * streams replaced by the calling thread. {@code SecurityConfigTest} proves the same dispatch with a real token, from
 * the header and from the cookie.
 */
@WebMvcTest(NotificationStreamController.class)
@Import({
    SecurityConfig.class,
    EventStreamService.class,
    NotificationStreamService.class,
    NotificationStreamListener.class,
    NotificationStreamControllerTest.CallingThread.class
})

class NotificationStreamControllerTest {

    private static final String STREAM = "/api/notifications/stream";
    private static final String PING = ":ping\n\n";
    private static final String ALICE = "alice@example.com";
    private static final String BOB = "bob@example.com";
    private static final long ALICE_ID = 1L;
    private static final long BOB_ID = 2L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NotificationStreamListener listener;

    @MockitoBean
    private UserDirectoryService userDirectory;

    @MockitoBean
    private SocialInboxService notificationService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @BeforeEach
    void signUp() {
        when(userDirectory.requireIdByEmail(ALICE)).thenReturn(ALICE_ID);
        when(userDirectory.requireIdByEmail(BOB)).thenReturn(BOB_ID);
        when(notificationService.latest(ALICE_ID, InboxClient.CURRENT)).thenReturn(41L);
        when(notificationService.unreadCount(ALICE_ID, InboxClient.CURRENT)).thenReturn(3L);
        when(notificationService.latest(BOB_ID, InboxClient.CURRENT)).thenReturn(7L);
        when(notificationService.unreadCount(BOB_ID, InboxClient.CURRENT)).thenReturn(0L);
    }

    @Test
    void anAnonymousCallIsUnauthorized() throws Exception {
        MvcResult result = mvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(result.getRequest().isAsyncStarted()).isFalse();
        verifyNoInteractions(userDirectory);
    }

    @Test
    void theStreamHearsOfEachNotificationOfTheUser() throws Exception {
        MvcResult stream = open(get(STREAM).with(user(ALICE)));

        listener.onCreated(new NotificationCreatedEvent(5L, ALICE_ID, NotificationType.COMMENT_REPLY));
        listener.onAccountDeleted(new AccountDeletedEvent(ALICE_ID));

        MvcResult ended = mvc.perform(asyncDispatch(stream)).andReturn();

        assertThat(ended.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(ended.getResponse().getContentAsString())
                .isEqualTo(PING + "event:notification\ndata: {\"seq\":41,\"unreadCount\":3}\n\n");
    }

    @Test
    void theStreamHearsOfEachMarkAsReadOfTheUser() throws Exception {
        MvcResult stream = open(get(STREAM).with(user(ALICE)));

        listener.onRead(new NotificationReadEvent(ALICE_ID));
        listener.onAccountDeleted(new AccountDeletedEvent(ALICE_ID));

        MvcResult ended = mvc.perform(asyncDispatch(stream)).andReturn();

        assertThat(ended.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(ended.getResponse().getContentAsString())
                .isEqualTo(PING + "event:notification\ndata: {\"seq\":41,\"unreadCount\":3}\n\n");
    }

    @Test
    void theStreamIsNeitherCachedNorBufferedOnTheWay() throws Exception {
        MvcResult stream = open(get(STREAM).with(user(ALICE)));

        assertThat(stream.getResponse().getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
        assertThat(stream.getResponse().getHeader("X-Accel-Buffering")).isEqualTo("no");
        assertThat(stream.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-cache");

        listener.onAccountDeleted(new AccountDeletedEvent(ALICE_ID));
        mvc.perform(asyncDispatch(stream));
    }

    @Test
    void twoPhonesOfOneMemberSeeOnlyTheCountsTheyCanOpen() throws Exception {
        when(notificationService.latest(ALICE_ID, InboxClient.CLASSIC)).thenReturn(37L);
        when(notificationService.unreadCount(ALICE_ID, InboxClient.CLASSIC)).thenReturn(1L);
        var classic = open(get(STREAM).with(user(ALICE)).header(HttpHeaders.USER_AGENT, "okhttp/5.0.0"));
        var current = open(get(STREAM).with(user(ALICE)).header(HttpHeaders.USER_AGENT, "okhttp/5.0.0")
                .header("X-Inbox", "2"));

        listener.onRead(new NotificationReadEvent(ALICE_ID));
        listener.onAccountDeleted(new AccountDeletedEvent(ALICE_ID));

        assertThat(mvc.perform(asyncDispatch(classic)).andReturn().getResponse().getContentAsString())
                .contains("{\"seq\":37,\"unreadCount\":1}").doesNotContain("\"seq\":41");
        assertThat(mvc.perform(asyncDispatch(current)).andReturn().getResponse().getContentAsString())
                .contains("{\"seq\":41,\"unreadCount\":3}").doesNotContain("\"seq\":37");
    }

    @Test
    void theStreamOfAUserNeverCarriesTheBellOfAnother() throws Exception {
        MvcResult alice = open(get(STREAM).with(user(ALICE)));
        MvcResult bob = open(get(STREAM).with(user(BOB)));

        listener.onCreated(new NotificationCreatedEvent(6L, BOB_ID, NotificationType.MENTION));
        listener.onAccountDeleted(new AccountDeletedEvent(ALICE_ID));
        listener.onAccountDeleted(new AccountDeletedEvent(BOB_ID));

        assertThat(mvc.perform(asyncDispatch(alice)).andReturn().getResponse().getContentAsString()).isEqualTo(PING);
        assertThat(mvc.perform(asyncDispatch(bob)).andReturn().getResponse().getContentAsString())
                .isEqualTo(PING + "event:notification\ndata: {\"seq\":7,\"unreadCount\":0}\n\n");
    }

    private MvcResult open(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult stream = mvc.perform(request.accept(MediaType.TEXT_EVENT_STREAM)).andReturn();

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
