package com.novelrealm.module.release;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(ReleaseController.class)
@Import({SecurityConfig.class, ReleaseConfig.class, ReleaseService.class})
@TestPropertySource(properties = {"NOVELREALM_VERSION=1.4.0", "NOVELREALM_APP_VERSION=1.3.0"})
class ReleaseControllerTest {

    private static final String RELEASES = "https://github.com/novel-realm/Novel-Realm/releases";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @Test
    void anAnonymousCallLearnsTheReleaseAndWhereItsApkIs() {
        assertThat(mvc.get().uri("/api/releases/latest"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {
                          "version": "1.3.0",
                          "apkUrl": "%s/download/v1.3.0/novel-realm-1.3.0.apk",
                          "notesUrl": "%s/tag/v1.3.0",
                          "minimumVersion": null
                        }
                        """.formatted(RELEASES, RELEASES));
    }

    @Test
    void aServerWithoutAReleaseAdvertisesNone() {
        LatestReleaseResponse latest = new ReleaseService(new ReleaseProperties("", "", "", "novel-realm/Novel-Realm"))
                .latest();

        assertThat(latest).isEqualTo(new LatestReleaseResponse(null, null, null, null));
    }

    @Test
    void anOlderDeploymentAdvertisesTheServerVersionAndTheConfiguredMinimum() {
        LatestReleaseResponse latest = new ReleaseService(
                new ReleaseProperties(" 1.4.0 ", " ", "1.3.0", "novel-realm/Novel-Realm"))
                .latest();

        assertThat(latest.version()).isEqualTo("1.4.0");
        assertThat(latest.apkUrl()).isEqualTo(RELEASES + "/download/v1.4.0/novel-realm-1.4.0.apk");
        assertThat(latest.notesUrl()).isEqualTo(RELEASES + "/tag/v1.4.0");
        assertThat(latest.minimumVersion()).isEqualTo("1.3.0");
    }
}
