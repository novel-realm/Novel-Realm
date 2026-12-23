package com.novelrealm.module.passage.comment;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.mention.ConversationRole;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.discussion.mention.MentionSuggestionService;
import com.novelrealm.module.discussion.mention.ParticipantProjection;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;

@Service
class PassageParticipantService {

    private final PassageThreadService threadService;
    private final UserDirectoryService userDirectory;
    private final MentionSuggestionService mentionSuggestions;

    PassageParticipantService(
            PassageThreadService threadService,
            UserDirectoryService userDirectory,
            MentionSuggestionService mentionSuggestions) {
        this.threadService = threadService;
        this.userDirectory = userDirectory;
        this.mentionSuggestions = mentionSuggestions;
    }

    /** A stale reply target loses its ranking boost. The passage can still supply suggestions. */
    @Transactional(readOnly = true)
    List<MentionSuggestionResponse> suggest(
            String email, Long chapterId, AnchorRequest passage, @Nullable String query, @Nullable Long replyToId) {
        Long requesterId = userDirectory.requireIdByEmail(email);
        List<PassageAnnotationEntity> latestFirst =
                threadService.commentsOf(chapterId, passage, requesterId).reversed().stream()
                        .filter(comment -> !comment.isDeleted())
                        .toList();

        return mentionSuggestions.suggest(requesterId, query, participants(latestFirst, replyToId));
    }

    private static List<ParticipantProjection> participants(
            List<PassageAnnotationEntity> latestFirst, @Nullable Long replyToId) {
        List<ParticipantProjection> participants = new ArrayList<>();

        answered(latestFirst, replyToId).ifPresent(answered -> {
            participants.add(new ParticipantProjection(answered.getUserId(), ConversationRole.REPLIED_AUTHOR));
            latestFirst.stream()
                    .filter(comment -> rootIdOf(comment).equals(rootIdOf(answered)))
                    .forEach(comment -> participants.add(
                            new ParticipantProjection(comment.getUserId(), ConversationRole.THREAD_PARTICIPANT)));
        });
        latestFirst.forEach(comment -> participants.add(
                new ParticipantProjection(comment.getUserId(), ConversationRole.PASSAGE_COMMENTER)));
        return participants;
    }

    private static Optional<PassageAnnotationEntity> answered(
            List<PassageAnnotationEntity> comments, @Nullable Long replyToId) {
        return comments.stream()
                .filter(comment -> Objects.equals(comment.getId(), replyToId))
                .findFirst();
    }

    private static Long rootIdOf(PassageAnnotationEntity comment) {
        return comment.getThreadRoot().getId();
    }
}
