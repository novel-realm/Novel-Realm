package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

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
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(controllers = ModerationActionController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OncePerRequestFilter.class))
@WithMockUser("someone@example.test")
class ModerationActionControllerTest {

    private static final String ACTIONS = "/api/admin/moderation/actions";

    @Autowired private MockMvcTester mvc;
    @MockitoBean private AdminAccessService admins;
    @MockitoBean private ModerationLogService log;
    @MockitoBean private ModerationUndoService undo;

    @Test
    void theLogOfOneMemberIsAskedByTheirId() {
        when(log.actions(7L, 1, 20)).thenReturn(new ModerationActionPageResponse(List.of(), 20));

        assertThat(mvc.get().uri(ACTIONS + "?memberId=7&page=1")).hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("{\"actions\": [], \"total\": 20}");
    }

    @Test
    void anActionThatCannotBeUndoneSaysSo() {
        doThrow(new ApiException(ModerationErrorKind.ACTION_NOT_UNDOABLE)).when(undo).undo(3);

        assertThat(mvc.post().uri(ACTIONS + "/3/undo").with(csrf())).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("ACTION_NOT_UNDOABLE");
    }

    @Test
    void aMemberWhoIsNotAnAdministratorNeitherReadsNorUndoesAnything() {
        doThrow(new AdminAccessDeniedException()).when(admins).require(any());

        assertThat(mvc.get().uri(ACTIONS)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri(ACTIONS + "/3/undo").with(csrf())).hasStatus(HttpStatus.FORBIDDEN);
        verifyNoInteractions(log, undo);
    }
}
