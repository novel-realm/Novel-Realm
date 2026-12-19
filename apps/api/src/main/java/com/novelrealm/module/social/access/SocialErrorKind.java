package com.novelrealm.module.social.access;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.novelrealm.platform.web.ErrorKind;

public enum SocialErrorKind implements ErrorKind {
    COMMUNITY_TERMS_REQUIRED(HttpStatus.FORBIDDEN),
    POST_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS),
    IMAGES_NOT_YET_ALLOWED(HttpStatus.FORBIDDEN),
    IMAGE_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS),
    SELF_TARGET(HttpStatus.BAD_REQUEST),
    RESOURCE_UNAVAILABLE(HttpStatus.NOT_FOUND),
    POST_DISCUSSION_HIDDEN(HttpStatus.FORBIDDEN),
    REPLY_REQUIRED(HttpStatus.BAD_REQUEST),
    SOCIAL_TEXT_TOO_LONG(HttpStatus.BAD_REQUEST),
    INVALID_POST_CURSOR(HttpStatus.BAD_REQUEST),
    UNKNOWN_FEED(HttpStatus.BAD_REQUEST),
    SOCIAL_ID_REQUIRED(HttpStatus.BAD_REQUEST),
    SOCIAL_ID_INVALID(HttpStatus.BAD_REQUEST),
    TOO_MANY_SHOWCASE_NOVELS(HttpStatus.BAD_REQUEST),
    UNKNOWN_ACCENT(HttpStatus.BAD_REQUEST),
    SHELVES_NOT_DISTINCT(HttpStatus.BAD_REQUEST),
    NOVELS_NOT_DISTINCT(HttpStatus.BAD_REQUEST),
    NOVEL_UNAVAILABLE(HttpStatus.BAD_REQUEST),
    INVALID_COMMENT_CURSOR(HttpStatus.BAD_REQUEST),
    UNKNOWN_TIME_ZONE(HttpStatus.BAD_REQUEST),
    REPORT_REASON_REQUIRED(HttpStatus.BAD_REQUEST),
    MEMBER_ALREADY_REPORTED(HttpStatus.CONFLICT),
    CANNOT_REPORT_OWN_POST(HttpStatus.BAD_REQUEST),
    CHAPTER_NOT_IN_POST_NOVEL(HttpStatus.BAD_REQUEST),
    POST_TOO_LONG(HttpStatus.BAD_REQUEST),
    TOO_MANY_IMAGES(HttpStatus.BAD_REQUEST),
    ALT_TOO_LONG(HttpStatus.BAD_REQUEST),
    POST_PASSAGE_HIDDEN(HttpStatus.FORBIDDEN),
    INVALID_IDEMPOTENCY_KEY(HttpStatus.BAD_REQUEST),
    POST_SINGLE_ATTACHMENT(HttpStatus.BAD_REQUEST),
    QUOTE_NOVEL_MISMATCH(HttpStatus.BAD_REQUEST),
    QUOTE_CHAPTER_MISMATCH(HttpStatus.BAD_REQUEST),
    QUOTE_ALREADY_POSTED(HttpStatus.CONFLICT),
    REVIEW_NOVEL_MISMATCH(HttpStatus.BAD_REQUEST),
    REVIEW_ALREADY_POSTED(HttpStatus.CONFLICT),
    POST_EMPTY(HttpStatus.BAD_REQUEST),
    POST_CHAPTER_NOVEL_MISMATCH(HttpStatus.BAD_REQUEST),
    IMAGE_EXPIRED(HttpStatus.BAD_REQUEST),
    POST_KEY_REUSED(HttpStatus.CONFLICT),
    POST_REMOVED(HttpStatus.GONE);

    private final HttpStatus status;

    SocialErrorKind(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public List<String> args() {
        return switch (this) {
            case POST_DAILY_LIMIT, IMAGE_DAILY_LIMIT -> List.of("limit");
            case TOO_MANY_SHOWCASE_NOVELS, POST_TOO_LONG, TOO_MANY_IMAGES, ALT_TOO_LONG -> List.of("max");
            default -> List.of();
        };
    }
}
