package com.novelrealm.module.discussion.message;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum DiscussionErrorKind implements ErrorKind {
    COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    COMMENT_NOT_OWNED(HttpStatus.FORBIDDEN),
    MESSAGE_EMPTY(HttpStatus.BAD_REQUEST),
    MESSAGE_TOO_LONG(HttpStatus.BAD_REQUEST),
    TOO_MANY_MENTIONS(HttpStatus.BAD_REQUEST),
    GIF_NOT_FROM_PICKER(HttpStatus.BAD_REQUEST),
    GIF_URL_INVALID(HttpStatus.BAD_REQUEST),
    INVALID_VOTE(HttpStatus.BAD_REQUEST),
    INVALID_EMOJI(HttpStatus.BAD_REQUEST),
    GIFS_DISABLED(HttpStatus.SERVICE_UNAVAILABLE),
    GIF_SEARCH_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    GIF_FAVORITE_LIMIT(HttpStatus.CONFLICT),
    GIF_FAVORITE_INVALID(HttpStatus.BAD_REQUEST),
    GIF_FAVORITE_ID_REQUIRED(HttpStatus.BAD_REQUEST),
    GIF_FAVORITE_ID_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_URL_REQUIRED(HttpStatus.BAD_REQUEST),
    GIF_URL_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_PREVIEW_URL_REQUIRED(HttpStatus.BAD_REQUEST),
    GIF_PREVIEW_URL_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_WIDTH_INVALID(HttpStatus.BAD_REQUEST),
    GIF_HEIGHT_INVALID(HttpStatus.BAD_REQUEST),
    GIF_TITLE_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_FAVORITES_REQUIRED(HttpStatus.BAD_REQUEST),
    VOTE_REQUIRED(HttpStatus.BAD_REQUEST),
    GIF_ID_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_SIZE_INVALID(HttpStatus.BAD_REQUEST),
    EMOJI_REQUIRED(HttpStatus.BAD_REQUEST),
    COMMENT_GIF_URL_TOO_LONG(HttpStatus.BAD_REQUEST),
    GIF_FAVORITE_IMPORT_TOO_LARGE(HttpStatus.BAD_REQUEST);

    private final HttpStatus status;

    DiscussionErrorKind(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public List<String> args() {
        return switch (this) {
            case MESSAGE_TOO_LONG, TOO_MANY_MENTIONS, GIF_FAVORITE_LIMIT, GIF_FAVORITE_IMPORT_TOO_LARGE -> List.of("max");
            default -> List.of();
        };
    }
}
