package com.novelrealm.module.messaging.delivery;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Only previews the recipient still allows, ordered from oldest to newest for Android's message history. */
public record DirectAlertResponse(long recipientId, long conversationId, long senderId, String senderName,
        List<PreviewResponse> messages) {

    public record PreviewResponse(long messageId, String previewKind, String preview, long sentAt,
            @Schema(defaultValue = "false") boolean spoilerHidden) {}
}
