package com.novelrealm.module.moderation.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.filter.OncePerRequestFilter;

import com.novelrealm.module.account.admin.AdminAccessDeniedException;
import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.moderation.action.ModerationActionKind;
import com.novelrealm.module.moderation.action.ModerationActionResponse;
import com.novelrealm.module.moderation.action.ModerationActionResponse.ActionMailResponse;
import com.novelrealm.module.moderation.casefile.ModerationMoveKind;

@WebMvcTest(controllers = CaseDecisionController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser(CaseDecisionControllerTest.CALLER)
class CaseDecisionControllerTest {

    static final String CALLER = "someone@example.test";

    private static final String DECISION = "/api/admin/moderation/cases/9/decision";
    private static final String HIDE = "/api/admin/moderation/messages/POST/5/hide";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private CaseDecisionService service;

    @Test
    void aDecisionAnswersItsLineOfTheLog() {
        var decision = new ModerationDecisionRequest(ModerationMoveKind.HIDE_UNTIL_CHAPTER, ReportReason.SPOILER, 551L,
                SuspensionLengthType.ONE_DAY, "Wait for them.");
        when(service.decide(CALLER, 9, decision)).thenReturn(new ModerationActionResponse(3, ModerationActionKind.HID_UNTIL_CHAPTER,
                7, "Arcadia", ReportReason.SPOILER, "551", SuspensionLengthType.ONE_DAY, "Kaelis",
                Instant.parse("2026-12-24T10:00:00Z"), null, true, new ActionMailResponse("Wait for them.", null, true)));

        assertThat(mvc.post().uri(DECISION).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"move": "HIDE_UNTIL_CHAPTER", "reason": "SPOILER", "chapter": 551, "suspension": "ONE_DAY",
                 "message": "Wait for them."}
                """)).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                        {"id": 3, "kind": "HID_UNTIL_CHAPTER", "detail": "551", "suspension": "ONE_DAY", "undoable": true,
                         "mail": {"text": "Wait for them.", "sentAt": null, "waiting": true}}
                        """);
    }

    @Test
    void aDecisionWithoutAMoveOrWithAMessageTooLongIsRefused() {
        assertThat(mvc.post().uri(DECISION).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"SPAM\", \"message\": \"" + "a".repeat(1001) + "\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                        {"violations": [{"field": "message", "code": "SOCIAL_TEXT_TOO_LONG"}, {"field": "move", "code": "FIELD_REQUIRED"}]}
                        """);
        verifyNoInteractions(service);
    }

    @Test
    void aMessageIsHiddenByItsKindAndId() {
        when(service.hide(CALLER, Target.POST, 5)).thenReturn(new ModerationActionResponse(3, ModerationActionKind.HID_MESSAGE, 7,
                "Arcadia", null, null, null, "Kaelis", Instant.parse("2026-12-24T10:00:00Z"), null, true, null));

        assertThat(mvc.post().uri(HIDE).with(csrf())).hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.kind")
                .isEqualTo("HID_MESSAGE");
    }

    @Test
    void aMemberWhoIsNotAnAdministratorDecidesNothing() {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.post().uri(DECISION).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"move\": \"DISMISS\", \"reason\": \"SPAM\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri(HIDE).with(csrf())).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(service);
    }
}
