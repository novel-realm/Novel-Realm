package com.novelrealm.module.catalog.curation;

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
import com.novelrealm.module.catalog.curation.DuplicatedNovelListResponse.DuplicatedNovelResponse;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(controllers = DuplicatedNovelController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser
class DuplicatedNovelControllerTest {

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private DuplicatedNovelService duplicates;

    @Test
    void answersAnAdministratorWithTheWorksToMerge() {
        when(duplicates.duplicates()).thenReturn(new DuplicatedNovelListResponse(
                List.of(new DuplicatedNovelResponse("Lantern City", true, List.of()))));

        assertThat(mvc.get().uri("/api/admin/works/duplicates")).hasStatusOk()
                .bodyJson().extractingPath("$.novels[0].title").isEqualTo("Lantern City");
    }

    @Test
    void refusesAMemberWhoIsNotAnAdministrator() {
        doThrow(new ApiException(Platform.ACCESS_FORBIDDEN)).when(admins).require(any());

        assertThat(mvc.get().uri("/api/admin/works/duplicates")).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(duplicates);
    }
}
