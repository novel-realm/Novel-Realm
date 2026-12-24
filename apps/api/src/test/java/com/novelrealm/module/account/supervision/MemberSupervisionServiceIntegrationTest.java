package com.novelrealm.module.account.supervision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import jakarta.persistence.EntityManager;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

@SpringBootTest(properties = "app.admin-emails=safety@example.test")
@Import(PostgresContainerConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
@Transactional
class MemberSupervisionServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MemberSupervisionService supervision;
    @Autowired private MemberSuspensionService suspensions;
    @Autowired private PasswordEncoder encoder;
    @Autowired private FileStorageService files;
    @Autowired private EntityManager entities;

    private Rows rows;
    private long member;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        member = rows.member("Member", 30);
    }

    @Test
    void aRenameObeysTheRulesOfAMembersOwn() {
        rows.member("Taken", 30);

        assertThat(supervision.rename(member, "  New   name ")).isEqualTo("Member");
        assertThat(column("pseudo")).isEqualTo("New name");
        refused("PSEUDO_TAKEN", () -> supervision.rename(member, "taken"));
        refused("PSEUDO_LENGTH", () -> supervision.rename(member, " a "));
    }

    @Test
    void aTemporaryPasswordReplacesTheFormerOneAndEndsTheSessionsWithoutBeingLogged(CapturedOutput output) {
        String former = column("sessions_valid_from");

        String password = supervision.resetPassword(member);

        assertThat(password).matches("[A-HJKMNP-Za-hjkmnp-z2-9]{12}");
        assertThat(encoder.matches(password, column("password"))).isTrue();
        assertThat(column("sessions_valid_from")).isNotEqualTo(former);
        assertThat(output.getAll()).doesNotContain(password);
    }

    @Test
    void anAccountWithoutAPasswordHasNoneToReset() {
        jdbc.sql("UPDATE users SET password = NULL, provider = 'GOOGLE' WHERE id = ?").param(member).update();

        refused("PASSWORD_MANAGED_BY_GOOGLE", () -> supervision.resetPassword(member));
    }

    @Test
    void aClearedProfileComesBackWhereTheMemberLeftItEmpty() {
        jdbc.sql("UPDATE users SET bio = 'Words', avatar_url = '/a', banner_url = '/b' WHERE id = ?").param(member).update();

        var former = supervision.clearProfile(member);

        assertThat(former).isEqualTo(new ClearedProfileProjection("Words", "/a", "/b"));
        assertThat(profile()).isEqualTo(new ClearedProfileProjection(null, null, null));

        jdbc.sql("UPDATE users SET avatar_url = '/new' WHERE id = ?").param(member).update();
        entities.clear();
        supervision.restoreProfile(member, former);

        assertThat(profile()).isEqualTo(new ClearedProfileProjection("Words", "/new", "/b"));
    }

    @Test
    void theFilesOfAClearedProfileGoOnceNothingShowsThem() throws IOException {
        String gone = files.storeBytes(new byte[] {1}, member, "avatars", "jpg");
        String kept = files.storeBytes(new byte[] {1}, member, "banners", "jpg");
        Path goneFile = files.fileOf(gone).orElseThrow();
        Path keptFile = files.fileOf(kept).orElseThrow();
        jdbc.sql("UPDATE users SET banner_url = ? WHERE id = ?").params(kept, member).update();

        supervision.forgetProfile(new ClearedProfileProjection("Words", gone, kept));

        assertThat(List.of(goneFile, keptFile)).allMatch(Files::exists);

        try {
            TestTransaction.flagForCommit();
            TestTransaction.end();

            assertThat(goneFile).doesNotExist();
            assertThat(keptFile).exists();
        } finally {
            jdbc.sql("DELETE FROM users WHERE id = ?").param(member).update();
            Files.deleteIfExists(goneFile);
            Files.deleteIfExists(keptFile);
        }
    }

    @Test
    void anAdministratorIsNeverTheTargetButCountsWithTheTeam() {
        long admin = rows.member("Boss", 30);
        jdbc.sql("UPDATE users SET email = 'Safety@example.test' WHERE id = ?").param(admin).update();

        List.<Consumer<Long>>of(
                id -> supervision.rename(id, "Another"),
                supervision::resetPassword,
                supervision::clearProfile,
                supervision::requireUnprotectedAuthor,
                id -> suspensions.suspend(id, ReportReason.SPAM, SuspensionLengthType.ONE_DAY)
        ).forEach(action -> refused("ADMIN_PROTECTED", () -> action.accept(admin)));
        assertThat(supervision.isAdministrator(admin)).isTrue();
        assertThat(supervision.isAdministrator(member)).isFalse();

        supervision.setTeam(admin, true);

        assertThat(jdbc.sql("SELECT team FROM users WHERE id = ?").param(admin).query(Boolean.class).single()).isTrue();
    }

    @Test
    void whatAMemberOrAClosedAccountWroteIsWithinReach() {
        supervision.requireUnprotectedAuthor(member);
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), email = NULL, provider = NULL, password = NULL, pseudo = 'Deleted account'
                WHERE id = ?
                """).param(member).update();
        entities.clear();

        assertThatCode(() -> supervision.requireUnprotectedAuthor(member)).doesNotThrowAnyException();
    }

    @Test
    void anUnknownMemberIsNotFound() {
        List.<Consumer<Long>>of(
                id -> supervision.rename(id, "Another"),
                supervision::resetPassword,
                supervision::clearProfile,
                id -> supervision.restoreProfile(id, new ClearedProfileProjection("Words", null, null)),
                id -> supervision.setTeam(id, true)
        ).forEach(action -> refused("USER_NOT_FOUND", () -> action.accept(0L)));
    }

    private static void refused(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ApiException.class,
                refusal -> assertThat(refusal.code().name()).isEqualTo(code));
    }

    private String column(String name) {
        return jdbc.sql("SELECT " + name + "::text FROM users WHERE id = ?").param(member).query(String.class).single();
    }

    private ClearedProfileProjection profile() {
        return jdbc.sql("SELECT bio, avatar_url, banner_url FROM users WHERE id = ?").param(member)
                .query(ClearedProfileProjection.class).single();
    }
}
