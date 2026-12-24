package com.novelrealm.module.insight.retention;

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
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionMarkResponse;
import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

@WebMvcTest(controllers = RetentionInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser("someone@example.com")
class RetentionInsightControllerTest {

    private static final String RETENTION = "/api/admin/insight/retention";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private RetentionInsightService retentions;

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.get().uri(RETENTION)).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(retentions);
    }

    @Test
    void answersAnAdministratorForFourWeeksOfEveryoneUnlessAskedOtherwise() {
        var period = new InsightPeriodResponse(LocalDate.of(2026, 11, 27), LocalDate.of(2026, 12, 24), 28);
        when(retentions.retention(new InsightScopeRequest(28, InsightGroupType.ALL))).thenReturn(
                new RetentionInsightResponse(period,
                        List.of(new RetentionMarkResponse(1, 0.5, 4), new RetentionMarkResponse(30, null, 0)), 2,
                        List.of(1.0, 0.5), new FirstStepsResponse(5, 3, 2, 1, 1), List.of(), List.of(), List.of(),
                        List.of()));

        assertThat(mvc.get().uri(RETENTION)).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"period": {"days": 28}, "unopened": 2, "curve": [1.0, 0.5],
                 "marks": [{"day": 1, "share": 0.5, "members": 4}, {"day": 30, "members": 0}]}
                """);
    }
}
