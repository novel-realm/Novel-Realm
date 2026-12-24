package com.novelrealm.module.insight.novel;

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

@WebMvcTest(controllers = NovelInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser
class NovelInsightControllerTest {

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private NovelInsightService insights;

    @Test
    void answersAnAdministratorWithTheNovelsOfASource() {
        var scope = new InsightScopeRequest(7, InsightGroupType.TEAM);
        when(insights.novels(scope, "chikari")).thenReturn(new NovelInsightListResponse(scope.period(), 3, List.of()));

        assertThat(mvc.get().uri("/api/admin/insight/novels?days=7&group=TEAM&source=chikari")).hasStatusOk()
                .bodyJson().extractingPath("$.readers").isEqualTo(3);
    }

    @Test
    void refusesAPeriodThePagesDoNotOffer() {
        assertThat(mvc.get().uri("/api/admin/insight/novels/4?days=8")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("INVALID_PARAMETER");
        verifyNoInteractions(insights);
    }

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri("/api/admin/insight/novels/4")).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(insights);
    }
}
