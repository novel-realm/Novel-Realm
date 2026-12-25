package com.novelrealm.module.moderation.failure;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum ModerationErrorKind implements ErrorKind {
    CASE_NOT_OPEN(HttpStatus.NOT_FOUND),
    MOVE_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
    MESSAGE_NOT_SHOWN(HttpStatus.CONFLICT),
    ACTION_NOT_UNDOABLE(HttpStatus.CONFLICT);

    private final HttpStatus status;

    ModerationErrorKind(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public List<String> args() {
        return List.of();
    }
}
