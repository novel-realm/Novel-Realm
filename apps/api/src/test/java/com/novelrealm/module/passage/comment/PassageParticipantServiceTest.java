package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.mention.ConversationRole;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.discussion.mention.MentionSuggestionService;
import com.novelrealm.module.discussion.mention.ParticipantProjection;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class PassageParticipantServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 1L;
    private static final long CHAPTER_ID = 4L;
    private static final int BLOCK_INDEX = 2;
    private static final AnchorRequest BLOCK = new AnchorRequest(BLOCK_INDEX, null, null, null);
    private static final Anchor ANCHOR = new Anchor(CHAPTER_ID, BLOCK_INDEX, "hash", null, null);

    private final PassageThreadService threadService = mock(PassageThreadService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final MentionSuggestionService mentionSuggestions = mock(MentionSuggestionService.class);
    private final PassageParticipantService service =
            new PassageParticipantService(threadService, userDirectory, mentionSuggestions);

    @SuppressWarnings("unchecked")
    private final ArgumentCaptor<List<ParticipantProjection>> participants = ArgumentCaptor.forClass(List.class);

    private PassageAnnotationEntity firstRoot;
    private PassageAnnotationEntity answered;
    private PassageAnnotationEntity secondRoot;
    private PassageAnnotationEntity latestReply;

    @BeforeEach
    void seedThePassage() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        firstRoot = comment(10L, 20L, null);
        answered = comment(11L, 21L, firstRoot);
        secondRoot = comment(12L, 30L, null);
        latestReply = comment(13L, 22L, firstRoot);
        when(threadService.commentsOf(CHAPTER_ID, BLOCK, READER_ID))
                .thenReturn(List.of(firstRoot, answered, secondRoot, latestReply));
    }

    @Test
    void theAuthorAnsweredComesFirstThenItsThreadThenTheCommentersOfThePassageTheLatestFirst() {
        List<MentionSuggestionResponse> suggestions = List.of();
        when(mentionSuggestions.suggest(eq(READER_ID), eq("an"), participants.capture())).thenReturn(suggestions);

        assertThat(service.suggest(EMAIL, CHAPTER_ID, BLOCK, "an", 11L)).isSameAs(suggestions);
        assertThat(participants.getValue()).containsExactly(
                new ParticipantProjection(21L, ConversationRole.REPLIED_AUTHOR),
                new ParticipantProjection(22L, ConversationRole.THREAD_PARTICIPANT),
                new ParticipantProjection(21L, ConversationRole.THREAD_PARTICIPANT),
                new ParticipantProjection(20L, ConversationRole.THREAD_PARTICIPANT),
                new ParticipantProjection(22L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(30L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(21L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(20L, ConversationRole.PASSAGE_COMMENTER));
    }

    @Test
    void aCommentAnsweredElsewhereOnlyLosesItsPlace() {
        when(mentionSuggestions.suggest(eq(READER_ID), eq(""), participants.capture())).thenReturn(List.of());

        service.suggest(EMAIL, CHAPTER_ID, BLOCK, "", 99L);

        assertThat(participants.getValue()).containsExactly(
                new ParticipantProjection(22L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(30L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(21L, ConversationRole.PASSAGE_COMMENTER),
                new ParticipantProjection(20L, ConversationRole.PASSAGE_COMMENTER));
    }

    @Test
    void aBlockOutsideTheChapterIsRefused() {
        AnchorRequest outside = new AnchorRequest(7, null, null, null);
        when(threadService.commentsOf(CHAPTER_ID, outside, READER_ID))
                .thenThrow(new ApiException(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER));

        assertThatThrownBy(() -> service.suggest(EMAIL, CHAPTER_ID, outside, "an", null))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verifyNoInteractions(mentionSuggestions);
    }

    private static PassageAnnotationEntity comment(long id, long userId, @Nullable PassageAnnotationEntity parent) {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(userId, ANCHOR, parent, "Text");
        ReflectionTestUtils.setField(comment, "id", id);

        return comment;
    }
}
