package com.novelrealm;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.discussion.live.ChapterLiveResponse;
import com.novelrealm.module.messaging.stream.MessagingEvent.MessagingStreamResponse;
import com.novelrealm.module.notification.stream.NotificationStreamResponse;

class SpoilerCatalogueGateTest {

    private static final Set<String> WORDS = Set.of("body", "text", "quotedText", "reviewText", "quoteText",
            "excerpt", "passageExcerpt", "preview", "chapterTitle");

    @Test
    void everyResponseWithWordsCarriesAMarkOrHasAnExplicitReasonToOmitIt() throws IOException {
        var schemas = JsonMapper.shared().readTree(Files.readString(Path.of("openapi.json"))).at("/components/schemas");
        var unmarked = schemas.properties().stream().filter(entry -> entry.getKey().endsWith("Response"))
                .filter(entry -> entry.getValue().path("properties").propertyNames().stream().anyMatch(WORDS::contains))
                .filter(entry -> !entry.getValue().path("properties").has("spoiler")).map(Map.Entry::getKey).toList();

        assertThat(unmarked).as("Classify new text responses and test their spoiler handling").containsExactlyInAnyOrder(
                "PostContentResponse", "PostBookResponse", "SocialReplyResponse",
                "NotificationResponse", "SocialNoticeResponse", "AnnotationAnchorResponse",
                "PreviewResponse", "ReplyResponse",
                "ActionMailResponse", "ModerationCaseResponse", "ThreadLineResponse");
        assertThat(schemas.at("/SocialPostResponse/properties").propertyNames()).contains("spoiler", "spoilerHidden");
    }

    @Test
    void theStreamsCarryOnlyChangeSignals() {
        assertThat(NotificationStreamResponse.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("seq", "unreadCount");
        assertThat(ChapterLiveResponse.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("chapterId", "kind", "blockIndex");
        assertThat(MessagingStreamResponse.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("conversationId", "messageId", "kind", "typing", "expiresAt");
    }
}
