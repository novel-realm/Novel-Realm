package com.novelrealm.module.insight.member;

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

@WebMvcTest(controllers = MemberInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
class MemberInsightControllerTest {

    private static final String MEMBERS = "/api/admin/insight/members";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AdminAccessService admins;

    @MockitoBean
    private MemberInsightService members;

    @Test
    @WithMockUser("admin@example.com")
    void answersTheMembersOfTheScopeAskedFor() {
        var scope = new InsightScopeRequest(7, InsightGroupType.TEAM);
        when(members.members(scope, "chikari")).thenReturn(new MemberInsightListResponse(scope.period(), List.of()));

        assertThat(mvc.get().uri(MEMBERS + "?days=7&group=TEAM&source=chikari")).hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"period": {"days": 7}, "members": []}
                        """);
    }

    @Test
    @WithMockUser("admin@example.com")
    void answersAMissingMemberWithNotFound() {
        when(members.member(new InsightScopeRequest(28, InsightGroupType.ALL), 4))
                .thenThrow(new ApiException(Platform.RESOURCE_NOT_FOUND));

        assertThat(mvc.get().uri(MEMBERS + "/4")).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    @WithMockUser("reader@example.com")
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri(MEMBERS)).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("ACCESS_FORBIDDEN");
        assertThat(mvc.get().uri(MEMBERS + "/4")).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("ACCESS_FORBIDDEN");
        verifyNoInteractions(members);
    }
}
