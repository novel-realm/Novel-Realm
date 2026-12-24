package com.novelrealm.module.insight.appversion;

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
import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionInsightResponse;
import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionStatus;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(controllers = ApplicationInsightController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
class ApplicationInsightControllerTest {

    private static final String APPLICATION = "/api/admin/insight/application";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AdminAccessService admins;

    @MockitoBean
    private ApplicationInsightService versions;

    @Test
    @WithMockUser("admin@example.com")
    void answersTheVersionsOfTheGroupAskedFor() {
        when(versions.application(InsightGroupType.MEMBERS)).thenReturn(new ApplicationInsightResponse("1.13.0", null, 3, 2, 1,
                List.of(new AppVersionInsightResponse("1.13.0", 2, 1, 1, AppVersionStatus.LATEST))));

        assertThat(mvc.get().uri(APPLICATION + "?group=MEMBERS")).hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"latestVersion": "1.13.0", "minimumVersion": null, "phones": 3, "upToDate": 2,
                         "notificationsEnabled": 1, "versions": [{"version": "1.13.0", "members": 2, "activeMembers": 1,
                                                                  "notificationsEnabled": 1, "status": "LATEST"}]}
                        """);
    }

    @Test
    @WithMockUser("reader@example.com")
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri(APPLICATION)).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("ACCESS_FORBIDDEN");
        verifyNoInteractions(versions);
    }
}
