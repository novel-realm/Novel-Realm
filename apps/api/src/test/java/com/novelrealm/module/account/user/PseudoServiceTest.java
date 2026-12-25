package com.novelrealm.module.account.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.platform.web.ApiException;

class PseudoServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PseudoService service = new PseudoService(users);
    private final UserEntity user = new UserEntity("Alice", "alice@example.com", "hashed", AuthProviderType.LOCAL);

    @BeforeEach
    void save() {
        ReflectionTestUtils.setField(user, "id", 1L);
    }

    @Test
    void aPseudoIsStoredWithoutWhatShowsNothing() {
        service.rename(user, "  Alicia\u200B  Bell ");

        assertThat(user.getPseudo()).isEqualTo("Alicia Bell");
    }

    @Test
    void aPseudoThatShowsTooLittleIsRefusedWithTheLengthsAllowed() {
        assertThatThrownBy(() -> service.rename(user, " a\u200B\u200B "))
                .isInstanceOfSatisfying(ApiException.class, refusal -> {
                    assertThat(refusal.code()).isEqualTo(AccountErrorKind.PSEUDO_LENGTH);
                    assertThat(refusal.args()).isEqualTo(Map.of("min", 3, "max", 30));
                });
    }

    @Test
    void aPseudoAnotherMemberGoesByIsRefusedAndTheOldOneKept() {
        when(users.existsByPseudoIgnoreCaseAndIdNot(eq("bob"), any())).thenReturn(true);

        assertThatThrownBy(() -> service.rename(user, " bob "))
                .isInstanceOfSatisfying(ApiException.class,
                        refusal -> assertThat(refusal.code()).isEqualTo(AccountErrorKind.PSEUDO_TAKEN));
        assertThat(user.getPseudo()).isEqualTo("Alice");
    }

    @Test
    void anUnexpectedRefusalOfTheDatabaseIsNotReportedAsATakenPseudo() {
        DataIntegrityViolationException refused = new DataIntegrityViolationException("another constraint");
        doThrow(refused).when(users).flush();

        assertThatThrownBy(() -> service.rename(user, "Alicia")).isSameAs(refused);
    }
}
