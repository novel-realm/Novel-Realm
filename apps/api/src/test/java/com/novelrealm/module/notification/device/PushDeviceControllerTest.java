package com.novelrealm.module.notification.device;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(PushDeviceController.class)
@Import(SecurityConfig.class)
class PushDeviceControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final String DEVICE = """
            {"token": "abc", "notificationsEnabled": true, "socialEnabled": true, "reactionsEnabled": false,
             "appVersion": "1.5.0"}
            """;

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private PushDeviceService deviceService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void anAnonymousDeviceIsUnauthorized() {
        assertThat(mvc.post().uri("/api/me/devices").contentType(MediaType.APPLICATION_JSON).content(DEVICE))
                .hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(deviceService);
    }

    @Test
    void registerAnswersNoContent() {
        assertThat(mvc.post().uri("/api/me/devices").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content(DEVICE))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(deviceService).register(EMAIL, new PushDeviceRequest("abc", true, true, false, "1.5.0", null));
    }

    @Test
    void aDeviceWithoutATokenIsRefused() {
        assertThat(mvc.post().uri("/api/me/devices").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content(DEVICE.replace("\"abc\"", "\"\"")))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(deviceService);
    }

    @Test
    void removeAnswersNoContent() {
        assertThat(mvc.post().uri("/api/me/devices/remove").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\": \"abc\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(deviceService).remove(EMAIL, "abc");
    }
}
