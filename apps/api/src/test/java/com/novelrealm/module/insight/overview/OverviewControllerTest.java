package com.novelrealm.module.insight.overview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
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
import com.novelrealm.module.insight.overview.OverviewResponse.OverviewTodoResponse;
import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

@WebMvcTest(controllers = OverviewController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser("someone@example.com")
class OverviewControllerTest {

    private static final String OVERVIEW = "/api/admin/insight/overview";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private OverviewService overviews;

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.get().uri(OVERVIEW)).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(overviews);
    }

    @Test
    void answersAnAdministratorForThePeriodAndTheGroupAsked() {
        var period = new InsightPeriodResponse(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 24), 7);
        when(overviews.overview(new InsightScopeRequest(7, InsightGroupType.MEMBERS))).thenReturn(
                new OverviewResponse(period, List.of(), new OverviewTodoResponse(3, 2, 1),
                        new FirstStepsResponse(5, 4, 3, 2, 1), List.of(), List.of()));

        assertThat(mvc.get().uri(OVERVIEW + "?days=7&group=MEMBERS")).hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"period": {"from": "2026-12-18", "to": "2026-12-24", "days": 7},
                         "todo": {"reports": 3, "duplicatedNovels": 2, "unopenedMembers": 1},
                         "firstSteps": {"joined": 5, "keptNovel": 1}}
                        """);
    }

    @Test
    void refusesAPeriodNoPageOffers() {
        assertThat(mvc.get().uri(OVERVIEW + "?days=12")).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(overviews);
    }
}
