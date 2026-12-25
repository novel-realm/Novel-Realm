package com.novelrealm.module.account.user;

import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.platform.web.ApiException;

/** Renames an account, under the same rules whether the member or the team asks. */
@Service
public class PseudoService {

    private final UserRepository users;

    PseudoService(UserRepository users) {
        this.users = users;
    }

    /**
     * Flushes the new pseudo, so that a member who took it since the check is answered like one who had it before.
     *
     * @throws ApiException {@code PSEUDO_LENGTH} or {@code PSEUDO_TAKEN}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rename(UserEntity user, String pseudo) {
        String normalized = UserEntity.normalizePseudo(pseudo);

        if (normalized.length() < UserEntity.PSEUDO_MIN_LENGTH || normalized.length() > UserEntity.PSEUDO_MAX_LENGTH) {
            throw new ApiException(AccountErrorKind.PSEUDO_LENGTH,
                    Map.of("min", UserEntity.PSEUDO_MIN_LENGTH, "max", UserEntity.PSEUDO_MAX_LENGTH));
        }

        if (users.existsByPseudoIgnoreCaseAndIdNot(normalized, user.getId())) {
            throw new ApiException(AccountErrorKind.PSEUDO_TAKEN);
        }

        user.setPseudo(normalized);

        try {
            users.flush();
        } catch (DataIntegrityViolationException refused) {
            throw UserRepository.pseudoTaken(refused) ? new ApiException(AccountErrorKind.PSEUDO_TAKEN) : refused;
        }
    }
}
