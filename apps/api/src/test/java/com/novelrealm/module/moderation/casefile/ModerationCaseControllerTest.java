package com.novelrealm.module.moderation.casefile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.filter.OncePerRequestFilter;

import com.novelrealm.module.account.admin.AdminAccessDeniedException;
import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;

@WebMvcTest(controllers = ModerationCaseController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser("someone@example.test")
class ModerationCaseControllerTest {

    private static final String CASES = "/api/admin/moderation/cases";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private ModerationCaseService service;

    @Test
    void anAdministratorReadsTheQueue() {
        var waiting = new ModerationCaseResponse(9, Target.REPLY, ReportReason.HARASSMENT, "Nobody reads you", 7, "Zeph", 2,
                Instant.parse("2026-12-24T10:00:00Z"));
        when(service.openCases("4", 50)).thenReturn(new CursorPageResponse<>(List.of(waiting), "9"));

        assertThat(mvc.get().uri(CASES + "?cursor=4")).hasStatus(HttpStatus.OK).bodyJson().isStrictlyEqualTo("""
                {"items": [{"id": 9, "kind": "REPLY", "reason": "HARASSMENT", "excerpt": "Nobody reads you", "memberId": 7,
                  "pseudo": "Zeph", "reports": 2, "reportedAt": "2026-12-24T10:00:00Z"}], "nextCursor": "9"}
                """);
    }

    @Test
    void aSettledCaseIsNoLongerFound() {
        when(service.openCase(9)).thenThrow(new ApiException(ModerationErrorKind.CASE_NOT_OPEN));

        assertThat(mvc.get().uri(CASES + "/9").header("Accept-Language", "en")).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("""
                        {"code": "CASE_NOT_OPEN", "message": "This report is already settled."}
                        """);
    }

    @ParameterizedTest
    @ValueSource(strings = {CASES, CASES + "/9"})
    void aMemberWhoIsNotAnAdministratorReadsNoReport(String route) {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.get().uri(route)).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(service);
    }
}
