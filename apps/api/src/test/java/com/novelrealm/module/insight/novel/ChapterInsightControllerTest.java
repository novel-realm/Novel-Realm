package com.novelrealm.module.insight.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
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

@WebMvcTest(controllers = ChapterInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser
class ChapterInsightControllerTest {

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private ChapterInsightService insights;

    @Test
    void answersAnAdministratorWithTheChaptersOfEveryNovel() {
        when(insights.chapters(new InsightScopeRequest(28, InsightGroupType.ALL), null)).thenReturn(List.of(
                new ChapterInsightResponse(4, "Lantern City", 9, 12, 1, 2, 0, 0, 0, 2, Instant.EPOCH)));

        assertThat(mvc.get().uri("/api/admin/insight/chapters")).hasStatusOk()
                .bodyJson().extractingPath("$.chapters[0].chapter").isEqualTo(12);
    }

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri("/api/admin/insight/chapters")).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(insights);
    }
}
