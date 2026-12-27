package com.novelrealm.module.notification.bell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.read.NotificationReadResponse;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final NotificationResponse REPLY = new NotificationResponse(
            5L, 41L, NotificationType.COMMENT_REPLY, 2L, "Bob", null, 3L, "Le roman", null, 4L, 7, "Le pont",
            SourceKind.PASSAGE_COMMENT, 9L, 12, "Bien vu", 1, false, Instant.parse("2026-01-01T00:00:00Z"), null, null, false);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void anAnonymousCallIsUnauthorized() {
        assertThat(mvc.get().uri("/api/notifications")).hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(notificationService);
    }

    @Test
    void listAnswersAPageOfTheBellOfTheSignedInUser() {
        when(notificationService.list(EMAIL, true, null, 1, 5))
                .thenReturn(new PageImpl<>(List.of(REPLY), PageRequest.of(1, 5), 6));

        assertThat(mvc.get().uri("/api/notifications")
                        .param("unreadOnly", "true").param("page", "1").param("size", "5")
                        .with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {
                          "content": [{
                            "id": 5, "seq": 41, "type": "COMMENT_REPLY",
                            "actorId": 2, "actorPseudo": "Bob", "actorAvatarUrl": null, "actorDeleted": false,
                            "novelId": 3, "novelTitle": "Le roman", "novelCoverUrl": null,
                            "chapterId": 4, "chapterNumber": 7, "chapterTitle": "Le pont",
                            "commentKind": "PASSAGE_COMMENT", "commentId": 9, "blockIndex": 12,
                            "excerpt": "Bien vu", "eventCount": 1, "read": false,
                            "createdAt": "2026-01-01T00:00:00Z", "novelRef": null, "chapterRef": null
                          }],
                          "page": 1, "size": 5, "totalElements": 6, "totalPages": 2
                        }
                        """);
    }

    @Test
    void listDefaultsToTheFirstPageOfEverything() {
        when(notificationService.list(EMAIL, false, null, 0, 20)).thenReturn(new PageImpl<>(List.of()));

        assertThat(mvc.get().uri("/api/notifications").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().extractingPath("$.content").asArray().isEmpty();
    }

    @Test
    void listAfterASeqAsksOnlyForWhatCameSince() {
        when(notificationService.list(EMAIL, false, 40L, 0, 20)).thenReturn(new PageImpl<>(List.of(REPLY)));

        assertThat(mvc.get().uri("/api/notifications").param("after", "40").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().extractingPath("$.content[0].seq").isEqualTo(41);
    }

    @Test
    void getAnswersOneNotificationOfTheSignedInUser() {
        when(notificationService.get(EMAIL, 5L)).thenReturn(REPLY);

        assertThat(mvc.get().uri("/api/notifications/5").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().extractingPath("$.actorPseudo").isEqualTo("Bob");
    }

    @Test
    void getOfANotificationOfAnotherUserIsNotFound() {
        when(notificationService.get(EMAIL, 5L)).thenThrow(new ApiException(NotificationErrorKind.NOTIFICATION_NOT_FOUND));

        assertThat(mvc.get().uri("/api/notifications/5").with(user(EMAIL))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void unreadCountAnswersTheBadge() {
        when(notificationService.unreadCount(EMAIL)).thenReturn(3L);

        assertThat(mvc.get().uri("/api/notifications/unread-count").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("{\"count\": 3}");
    }

    @Test
    void onlyThePrincipalCanAcknowledgeTheirDisplayedTargets() {
        String path = "/api/notifications/comments/PASSAGE_COMMENT/9/read";
        assertThat(mvc.post().uri(path)).hasStatus(HttpStatus.UNAUTHORIZED);
        when(notificationService.markCommentRead(EMAIL, SourceKind.PASSAGE_COMMENT, 9L))
                .thenReturn(new NotificationReadResponse(2, 3));

        assertThat(mvc.post().uri(path).with(user(EMAIL))).hasStatusOk()
                .bodyJson().isStrictlyEqualTo("{\"marked\":2,\"unreadCount\":3}");
        assertThat(mvc.post().uri("/api/notifications/chapters/4/read").with(user(EMAIL)))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void checksThePostedIdsForTheSignedInAccount() {
        when(notificationService.unreadIds(EMAIL, List.of(3L, 4L))).thenReturn(List.of(4L));

        assertThat(mvc.get().uri("/api/notifications/unread-ids").param("ids", "3", "4").with(user(EMAIL)))
                .hasStatusOk().bodyJson().isStrictlyEqualTo("[4]");
    }

    @Test
    void aShadeCheckRejectsAnOversizedBatch() {
        String ids = String.join(",", Collections.nCopies(101, "1"));

        assertThat(mvc.get().uri("/api/notifications/unread-ids").param("ids", ids).with(user(EMAIL)))
                .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(notificationService);
    }

    @Test
    void markReadAnswersNoContent() {
        assertThat(mvc.post().uri("/api/notifications/9/read").with(user(EMAIL))).hasStatus(HttpStatus.NO_CONTENT);

        verify(notificationService).markRead(EMAIL, 9L);
    }

    @Test
    void markReadOfAnUnknownNotificationIsNotFound() {
        doThrow(new ApiException(NotificationErrorKind.NOTIFICATION_NOT_FOUND)).when(notificationService).markRead(EMAIL, 9L);

        assertThat(mvc.post().uri("/api/notifications/9/read").with(user(EMAIL)))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 404, "code": "NOTIFICATION_NOT_FOUND", "args": {}}
                        """);
    }

    @Test
    void markAllReadAnswersNoContent() {
        assertThat(mvc.post().uri("/api/notifications/read-all").with(user(EMAIL))).hasStatus(HttpStatus.NO_CONTENT);

        verify(notificationService).markAllRead(EMAIL);
    }
}
