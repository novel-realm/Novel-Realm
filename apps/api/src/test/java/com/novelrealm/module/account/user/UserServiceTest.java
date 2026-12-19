package com.novelrealm.module.account.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class UserServiceTest {

    private static final String EMAIL = "alice@example.com";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService service = new UserService(userRepository);

    @Test
    void aPublicProfileHidesTheEmail() {
        UserEntity account = withId(alice(), 1L);
        account.setLanguage("fr-CA");
        when(userRepository.visibleProfile(EMAIL, 1L)).thenReturn(Optional.of(account));

        assertThat(service.publicProfile(EMAIL, 1L)).satisfies(profile -> {
            assertThat(profile.pseudo()).isEqualTo("Alice");
            assertThat(profile.email()).isNull();
            assertThat(profile.language()).isNull();
        });
    }

    @Test
    void anUnknownIdHasNoPublicProfile() {
        when(userRepository.visibleProfile(EMAIL, 9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publicProfile(EMAIL, 9L))
                .isInstanceOf(UserNotFoundException.class)
                .extracting(exception -> ((UserNotFoundException) exception).code().name())
                .isEqualTo("USER_NOT_FOUND");
    }

    @Test
    void aBlankSearchSuggestsNobody() {
        assertThat(service.search(EMAIL, "   ")).isEmpty();
        assertThat(service.search(EMAIL, null)).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    void aSearchLeavesOutTheRequesterAndShowsOnlyThePublicFace() {
        UserEntity requester = withId(alice(), 1L);
        UserEntity other = withId(new UserEntity("Alicia", "alicia@example.com", "hash", AuthProviderType.LOCAL), 2L);
        other.setAvatarUrl("/uploads/avatars/a.png");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(requester));
        when(userRepository.findMembers("ali", 1L, 8)).thenReturn(List.of(other));

        List<UserSearchResponse> suggestions = service.search(EMAIL, "  ali ");

        assertThat(suggestions).containsExactly(new UserSearchResponse(2L, "Alicia", "/uploads/avatars/a.png"));
    }

    private static UserEntity alice() {
        return new UserEntity("Alice", EMAIL, "hash", AuthProviderType.LOCAL);
    }

    private static UserEntity withId(UserEntity user, Long id) {
        ReflectionTestUtils.setField(user, "id", id);

        return user;
    }
}
