package com.novelrealm.module.messaging.composition;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.SafeTextValidator;

public record MessageContentValidator(MessageKind kind, @Nullable String text, @Nullable GifAttachment gif,
        @Nullable Long object, @Nullable Long reply, List<Long> mentions, boolean spoiler, @Nullable Long printId,
        @Nullable Long quotePostId, @Nullable Long quoteMessageId) {

    public static MessageContentValidator from(DirectMessageRequest request) {
        boolean isText = request.kind() == MessageKind.TEXT;
        boolean isGif = request.kind() == MessageKind.GIF;
        var mentions = mentions(request.mentionedUserIds());

        if (request.printId() != null && request.kind() != MessageKind.QUOTE) {
            throw MessagingAccessService.invalid(MessagingErrorKind.CONTENT_KIND_MISMATCH);
        }

        boolean fromCard = request.quotePostId() != null || request.quoteMessageId() != null;

        if (fromCard && (request.kind() != MessageKind.QUOTE || request.printId() != null
                || (request.quotePostId() != null && request.quoteMessageId() != null))) {
            throw MessagingAccessService.invalid(MessagingErrorKind.CONTENT_KIND_MISMATCH);
        }

        if (isGif != (request.gifUrl() != null) || (isText || isGif || fromCard) == (request.objectId() != null)) {
            throw MessagingAccessService.invalid(MessagingErrorKind.CONTENT_KIND_MISMATCH);
        }

        return new MessageContentValidator(request.kind(), text(request.kind(), request.text(), mentions),
                isGif ? gifOf(request) : null, request.objectId(), request.replyToId(), mentions,
                Boolean.TRUE.equals(request.spoiler()), request.printId(), request.quotePostId(), request.quoteMessageId());
    }

    public @Nullable Long postId() {
        return kind == MessageKind.POST ? object : quotePostId;
    }

    private static GifAttachment gifOf(DirectMessageRequest request) {
        return GifAttachment.attached(request.gifUrl(), request.gifPreviewUrl())
                .map(gif -> gif.describedAs(request.gifId(), request.gifWidth(), request.gifHeight()))
                .orElseThrow(() -> MessagingAccessService.invalid(MessagingErrorKind.GIF_REQUIRED));
    }

    public static @Nullable String text(MessageKind kind, @Nullable String raw, List<Long> mentions) {
        if (raw == null && kind == MessageKind.TEXT) {
            throw MessagingAccessService.invalid(MessagingErrorKind.CONTENT_KIND_MISMATCH);
        }

        String text = SafeTextValidator.words(raw);

        if ((raw != null && raw.codePointCount(0, raw.length()) > 2000) || (kind == MessageKind.TEXT && text == null)) {
            throw new ApiException(MessagingErrorKind.MESSAGE_LENGTH, Map.of("min", 1, "max", 2000));
        }

        if (text == null && !mentions.isEmpty()) {
            throw MessagingAccessService.invalid(MessagingErrorKind.CONTENT_KIND_MISMATCH);
        }

        return text;
    }

    public static List<Long> mentions(@Nullable List<Long> ids) {
        return ids == null ? List.of() : ids.stream().distinct().sorted().toList();
    }

    public String fingerprint(long conversation) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");

            // The GIF counts by its URL alone, as before its id and size were kept: a retry keeps its fingerprint.
            String gifUrl = gif == null ? null : gif.url();

            for (Object part : new Object[] {conversation, kind, text, gifUrl, object, reply, mentions}) {
                if (part != null) {
                    digest.update(part.toString().getBytes(StandardCharsets.UTF_8));
                }

                digest.update((byte) 0);
            }

            // Only a mark extends the fingerprint so an outstanding retry still matches.
            if (spoiler) {
                digest.update((byte) 1);
            }

            if (printId != null) {
                digest.update((byte) 2);
                digest.update(printId.toString().getBytes(StandardCharsets.UTF_8));
            }

            if (quotePostId != null) {
                digest.update((byte) 3);
                digest.update(quotePostId.toString().getBytes(StandardCharsets.UTF_8));
            }

            if (quoteMessageId != null) {
                digest.update((byte) 4);
                digest.update(quoteMessageId.toString().getBytes(StandardCharsets.UTF_8));
            }

            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
