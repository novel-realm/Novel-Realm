package com.novelrealm.module.account.supervision;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.platform.web.ApiException;

/** Reads the account the team is about to change, locked until the change commits. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class SupervisedAccountService {

    private final UserRepository users;
    private final AdminAccessService admins;

    SupervisedAccountService(UserRepository users, AdminAccessService admins) {
        this.users = users;
        this.admins = admins;
    }

    /** @throws UserNotFoundException for an unknown or deleted member */
    UserEntity require(long memberId) {
        if (users.lockWriter(memberId) == null) {
            throw new UserNotFoundException(memberId);
        }

        return users.findById(memberId).orElseThrow(() -> new UserNotFoundException(memberId));
    }

    /**
     * @throws UserNotFoundException for an unknown or deleted member
     * @throws ApiException {@code ADMIN_PROTECTED} for an administrator
     */
    UserEntity requireUnprotected(long memberId) {
        UserEntity user = require(memberId);

        if (admins.isAdmin(user.getEmail())) {
            throw new ApiException(AccountErrorKind.ADMIN_PROTECTED);
        }

        return user;
    }

    /** A closed account has no email left, and belongs to no administrator. */
    boolean isAdministrator(long memberId) {
        return users.findById(memberId).filter(user -> !user.isDeleted() && admins.isAdmin(user.getEmail())).isPresent();
    }
}
