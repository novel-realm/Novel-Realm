package com.novelrealm.module.messaging.access;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum MessagingErrorKind implements ErrorKind {
    MESSAGE_SELF_TARGET(HttpStatus.BAD_REQUEST),
    REQUEST_NOT_ACCEPTED(HttpStatus.CONFLICT),
    CONVERSATION_UNAVAILABLE(HttpStatus.NOT_FOUND),
    MESSAGE_CLIENT_ID_REQUIRED(HttpStatus.BAD_REQUEST),
    MESSAGE_KIND_REQUIRED(HttpStatus.BAD_REQUEST),
    MESSAGE_GIF_URL_TOO_LONG(HttpStatus.BAD_REQUEST),
    MESSAGE_GIF_PREVIEW_URL_TOO_LONG(HttpStatus.BAD_REQUEST),
    MESSAGE_GIF_ID_TOO_LONG(HttpStatus.BAD_REQUEST),
    INVALID_MESSAGE_GIF(HttpStatus.BAD_REQUEST),
    INVALID_SHARED_OBJECT(HttpStatus.BAD_REQUEST),
    INVALID_MESSAGE_ID(HttpStatus.BAD_REQUEST),
    TOO_MANY_MESSAGE_MENTIONS(HttpStatus.BAD_REQUEST),
    MENTION_MEMBER_REQUIRED(HttpStatus.BAD_REQUEST),
    INVALID_MESSAGE_MEMBER(HttpStatus.BAD_REQUEST),
    MESSAGE_TEXT_REQUIRED(HttpStatus.BAD_REQUEST),
    CONTENT_KIND_MISMATCH(HttpStatus.BAD_REQUEST),
    GIF_REQUIRED(HttpStatus.BAD_REQUEST),
    MESSAGE_LENGTH(HttpStatus.BAD_REQUEST),
    UNKNOWN_INBOX(HttpStatus.BAD_REQUEST),
    INVALID_CONVERSATION_CURSOR(HttpStatus.BAD_REQUEST),
    RECIPIENT_REFUSES_MESSAGES(HttpStatus.FORBIDDEN),
    REQUEST_DECLINE_REQUIRED(HttpStatus.CONFLICT),
    NO_PENDING_REQUEST(HttpStatus.CONFLICT),
    CONVERSATION_SORT_REQUIRES_ACCEPTANCE(HttpStatus.CONFLICT),
    PIN_LIMIT(HttpStatus.CONFLICT),
    TYPING_SIGNAL_REQUIRED(HttpStatus.BAD_REQUEST),
    INVALID_MESSAGE_CURSOR(HttpStatus.BAD_REQUEST),
    MESSAGE_NOT_EDITABLE(HttpStatus.CONFLICT),
    EDIT_WINDOW_OVER(HttpStatus.CONFLICT),
    MESSAGE_REMOVED(HttpStatus.CONFLICT),
    MESSAGE_EMOJI_REQUIRED(HttpStatus.BAD_REQUEST),
    REPORT_TARGET_REQUIRED(HttpStatus.BAD_REQUEST),
    PROFILE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    MESSAGE_PROJECTION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    MESSAGE_KEY_REUSED(HttpStatus.CONFLICT),
    MESSAGE_DELETED_BY_YOU(HttpStatus.GONE),
    MENTION_UNAVAILABLE(HttpStatus.BAD_REQUEST),
    UNKNOWN_MESSAGING_RULE(HttpStatus.BAD_REQUEST),
    SHARED_QUOTE_HIDDEN(HttpStatus.FORBIDDEN);

    private final HttpStatus status;

    MessagingErrorKind(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public List<String> args() {
        return switch (this) {
            case MESSAGE_GIF_URL_TOO_LONG, MESSAGE_GIF_PREVIEW_URL_TOO_LONG, MESSAGE_GIF_ID_TOO_LONG, TOO_MANY_MESSAGE_MENTIONS, PIN_LIMIT -> List.of("max");
            case MESSAGE_LENGTH -> List.of("min", "max");
            case EDIT_WINDOW_OVER -> List.of("minutes");
            default -> List.of();
        };
    }
}
