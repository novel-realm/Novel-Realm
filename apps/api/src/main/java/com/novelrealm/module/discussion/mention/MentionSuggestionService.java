package com.novelrealm.module.discussion.mention;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;

@Service
public class MentionSuggestionService {

    public static final int MAX_SUGGESTIONS = 8;

    static final int MAX_PARTICIPANTS = 50;

    private final UserDirectoryService userDirectory;

    MentionSuggestionService(UserDirectoryService userDirectory) {
        this.userDirectory = userDirectory;
    }

    @Transactional(readOnly = true)
    public List<MentionSuggestionResponse> suggest(
            Long requesterId, @Nullable String query, List<ParticipantProjection> participants) {
        Map<Long, ConversationRole> roles = closestRoles(participants, requesterId);
        List<Long> closestFirst = List.copyOf(roles.keySet());

        return userDirectory.mentionCandidates(query == null ? "" : query, closestFirst, requesterId, MAX_SUGGESTIONS)
                .stream()
                .map(card -> MentionSuggestionResponse.from(card, roles.get(card.id())))
                .toList();
    }

    private static Map<Long, ConversationRole> closestRoles(List<ParticipantProjection> participants, Long requesterId) {
        Map<Long, ConversationRole> roles = new LinkedHashMap<>();
        List<ParticipantProjection> closestFirst = participants.stream()
                .filter(participant -> !participant.userId().equals(requesterId))
                .sorted(Comparator.comparing(ParticipantProjection::role))
                .toList();

        for (ParticipantProjection participant : closestFirst) {
            if (roles.size() == MAX_PARTICIPANTS) {
                break;
            }

            roles.putIfAbsent(participant.userId(), participant.role());
        }

        return roles;
    }
}
