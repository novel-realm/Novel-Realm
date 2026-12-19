package com.novelrealm.module.account.user;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The users as anyone signed in may see them: their public profiles, and the suggestions of a mention. */
@Service
class UserService {

    private static final int MAX_SUGGESTIONS = 8;

    private final UserRepository userRepository;

    UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    UserResponse publicProfile(String email, Long id) {
        return userRepository.visibleProfile(email, id)
                .map(UserResponse::publicView)
                .orElseThrow(() -> new UserNotFoundException(id));
    }

    @Transactional(readOnly = true)
    List<UserSearchResponse> search(String requesterEmail, @Nullable String query) {
        String cleaned = query == null ? "" : query.strip();

        if (cleaned.isEmpty()) {
            return List.of();
        }

        Long requesterId = userRepository.findByEmail(requesterEmail)
                .orElseThrow(() -> new UserNotFoundException(requesterEmail))
                .getId();
        return userRepository.findMembers(cleaned, requesterId, MAX_SUGGESTIONS).stream()
                .map(UserSearchResponse::from)
                .toList();
    }
}
