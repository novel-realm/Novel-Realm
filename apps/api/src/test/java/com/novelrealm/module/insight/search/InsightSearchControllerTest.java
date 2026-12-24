package com.novelrealm.module.insight.search;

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
import com.novelrealm.module.insight.search.InsightSearchResponse.FoundMemberResponse;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(controllers = InsightSearchController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser
class InsightSearchControllerTest {

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private InsightSearchService search;

    @Test
    void answersAnAdministratorWithWhatTheWordsFind() {
        when(search.search("quor")).thenReturn(
                new InsightSearchResponse(List.of(new FoundMemberResponse(3, "Quorra")), List.of()));

        assertThat(mvc.get().uri("/api/admin/insight/search?q=quor")).hasStatusOk()
                .bodyJson().extractingPath("$.members[0].pseudo").isEqualTo("Quorra");
    }

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri("/api/admin/insight/search?q=quor")).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(search);
    }
}
