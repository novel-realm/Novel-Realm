package com.novelrealm.module.insight.discussion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(controllers = DiscussionInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
class DiscussionInsightControllerTest {

    private static final String DISCUSSIONS = "/api/admin/insight/discussions";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AdminAccessService admins;

    @MockitoBean
    private DiscussionInsightService discussions;

    @Test
    @WithMockUser("admin@example.com")
    void answersTheDiscussionsOfFourWeeksByDefault() {
        var scope = new InsightScopeRequest(28, InsightGroupType.ALL);
        when(discussions.discussions(scope))
                .thenReturn(new DiscussionInsightResponse(scope.period(), List.of(), List.of(), List.of()));

        assertThat(mvc.get().uri(DISCUSSIONS)).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"period": {"days": 28}, "metrics": [], "novels": [], "members": []}
                """);
    }

    @Test
    @WithMockUser("reader@example.com")
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri(DISCUSSIONS)).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("ACCESS_FORBIDDEN");
        verifyNoInteractions(discussions);
    }
}
