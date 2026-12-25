package com.novelrealm.module.account.failure;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum AccountErrorKind implements ErrorKind {
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED), EMAIL_TAKEN(HttpStatus.CONFLICT), PSEUDO_TAKEN(HttpStatus.CONFLICT),
    PSEUDO_REQUIRED(HttpStatus.BAD_REQUEST), PSEUDO_LENGTH(HttpStatus.BAD_REQUEST), PSEUDO_IS_PASSWORD(HttpStatus.BAD_REQUEST),
    EMAIL_REQUIRED(HttpStatus.BAD_REQUEST),
    EMAIL_INVALID(HttpStatus.BAD_REQUEST), EMAIL_LENGTH(HttpStatus.BAD_REQUEST), PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST), PASSWORD_TOO_SHORT(HttpStatus.BAD_REQUEST),
    PASSWORD_TOO_LONG(HttpStatus.BAD_REQUEST),
    CURRENT_PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST), NEW_PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST), BIO_TOO_LONG(HttpStatus.BAD_REQUEST),
    WRONG_CURRENT_PASSWORD(HttpStatus.FORBIDDEN), PASSWORD_MANAGED_BY_GOOGLE(HttpStatus.CONFLICT), USER_NOT_FOUND(HttpStatus.NOT_FOUND),
    ADMIN_ONLY(HttpStatus.FORBIDDEN), LANGUAGE_INVALID(HttpStatus.BAD_REQUEST),
    COMMUNITY_TERMS_REQUIRED(HttpStatus.FORBIDDEN),
    ALREADY_REPORTED(HttpStatus.CONFLICT),
    ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN), ADMIN_PROTECTED(HttpStatus.CONFLICT),
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS);

    private final HttpStatus status;
    AccountErrorKind(HttpStatus status) { this.status = status; }
    @Override public HttpStatus status() { return status; }
    @Override public List<String> args() {
        return switch (this) {
            case PSEUDO_LENGTH, EMAIL_LENGTH -> List.of("min", "max");
            case PASSWORD_TOO_SHORT -> List.of("min");
            case PASSWORD_TOO_LONG -> List.of("value");
            case BIO_TOO_LONG -> List.of("max");
            case TOO_MANY_ATTEMPTS -> List.of("minutes");
            default -> List.of();
        };
    }
}
