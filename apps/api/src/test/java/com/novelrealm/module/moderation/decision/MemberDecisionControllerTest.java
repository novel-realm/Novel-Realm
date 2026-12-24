package com.novelrealm.module.moderation.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.filter.OncePerRequestFilter;

import com.novelrealm.module.account.admin.AdminAccessDeniedException;
import com.novelrealm.module.account.admin.AdminAccessService;

@WebMvcTest(controllers = MemberDecisionController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser(MemberDecisionControllerTest.CALLER)
class MemberDecisionControllerTest {

    static final String CALLER = "someone@example.test";

    private static final String MEMBER = "/api/admin/moderation/members/7";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private MemberDecisionService service;

    @Test
    void aTemporaryPasswordIsShownAndNeverCached() {
        when(service.resetPassword(CALLER, 7)).thenReturn(new TemporaryPasswordResponse("s3cret-once"));

        assertThat(mvc.post().uri(MEMBER + "/temporary-password").with(csrf())).hasStatus(HttpStatus.OK)
                .hasHeader("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate")
                .bodyJson().isStrictlyEqualTo("{\"password\": \"s3cret-once\"}");
    }

    @Test
    void theTeamIsAnsweredWithoutABody() {
        assertThat(mvc.put().uri(MEMBER + "/team").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"team\": true}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(service).setTeam(7, true);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "PUT | /pseudo | {\"pseudo\": \"Brume\"}", "POST | /temporary-password | {}",
        "PUT | /suspension | {\"length\": \"FINAL\", \"reason\": \"SPAM\"}", "DELETE | /suspension | {}",
        "PUT | /team | {\"team\": true}"})
    void aMemberWhoIsNotAnAdministratorTouchesNoAccount(String method, String route, String body) {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.method(HttpMethod.valueOf(method)).uri(MEMBER + route).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(service);
    }
}
