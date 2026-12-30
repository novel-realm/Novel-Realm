package com.novelrealm.module.passage.annotation;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum PassageErrorKind implements ErrorKind {
    ANNOTATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    PASSAGE_NOT_IN_CHAPTER(HttpStatus.BAD_REQUEST),
    SELECTION_EMPTY(HttpStatus.BAD_REQUEST),
    SELECTION_SPLITS_CHARACTER(HttpStatus.BAD_REQUEST),
    QUOTE_TOO_LONG(HttpStatus.BAD_REQUEST),
    QUOTE_NOT_FOUND(HttpStatus.NOT_FOUND),
    BLOCK_REQUIRED(HttpStatus.BAD_REQUEST),
    BLOCK_INDEX_INVALID(HttpStatus.BAD_REQUEST),
    SELECTION_START_REQUIRED(HttpStatus.BAD_REQUEST),
    SELECTION_START_INVALID(HttpStatus.BAD_REQUEST),
    SELECTION_END_REQUIRED(HttpStatus.BAD_REQUEST),
    SELECTION_END_INVALID(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_UNKNOWN_SCHEMA(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_UNKNOWN_LOOK(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_UNKNOWN_RATIO(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_INVALID_PICTURE(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_INVALID_CARD(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_INVALID_PASSAGE(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_LONG_REWRITE(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_TOO_MANY_MARKS(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_INVALID_LAYOUT(HttpStatus.BAD_REQUEST),
    QUOTE_CARD_PHOTO_FIRST(HttpStatus.CONFLICT),
    QUOTE_PRINT_IMAGE(HttpStatus.BAD_REQUEST),
    QUOTE_PRINT_NOT_FOUND(HttpStatus.NOT_FOUND),
    CARD_STYLE_NAME(HttpStatus.BAD_REQUEST),
    CARD_STYLE_LIMIT(HttpStatus.CONFLICT),
    CARD_STYLE_NOT_FOUND(HttpStatus.NOT_FOUND),
    ANCHOR_INVALID(HttpStatus.BAD_REQUEST),
    PASSAGE_HASH_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT),
    EXCERPT_TOO_LONG(HttpStatus.BAD_REQUEST),
    QUOTE_TEXT_INVALID(HttpStatus.BAD_REQUEST),
    ANNOTATION_SPOILER_HIDDEN(HttpStatus.FORBIDDEN);

    private final HttpStatus status;

    PassageErrorKind(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public List<String> args() {
        return switch (this) {
            case QUOTE_TOO_LONG, EXCERPT_TOO_LONG -> List.of("max");
            default -> List.of();
        };
    }
}
