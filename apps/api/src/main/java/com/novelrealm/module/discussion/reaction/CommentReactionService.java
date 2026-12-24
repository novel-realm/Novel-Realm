package com.novelrealm.module.discussion.reaction;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.EmojiValidator;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

/**
 * The emoji reactions on the discussion messages. A reader may put several emoji on one message, each once. The module
 * that owns the message checks that it exists before calling.
 */
@Service
public class CommentReactionService {

    private final CommunityPolicyService policy;
    private final CommentReactionRepository reactionRepository;
    private final UserDirectoryService userDirectory;

    CommentReactionService(
            CommunityPolicyService policy,
            CommentReactionRepository reactionRepository, UserDirectoryService userDirectory) {
        this.policy = policy;
        this.reactionRepository = reactionRepository;
        this.userDirectory = userDirectory;
    }

    /**
     * Whether the user has the emoji on the message.
     *
     * @throws ApiException when the string is not an emoji
     */
    @Transactional(readOnly = true)
    public boolean holds(SourceKind kind, Long messageId, Long userId, String rawEmoji) {
        return !reactionsOf(kind, messageId, userId, requireEmoji(rawEmoji)).isEmpty();
    }

    @Transactional(readOnly = true)
    public CommentReactionsResponse current(SourceKind kind, Long messageId, Long userId) {
        return summarize(kind, List.of(messageId), userId, userDirectory.hiddenFrom(userId))
                .getOrDefault(messageId, CommentReactionsResponse.none(messageId));
    }

    /**
     * Puts the emoji on the message, or removes it when the user had put it, and returns the reactions after it. The
     * toggles of one reader run one after the other: two taps at once would both find nothing to remove, and the
     * second insert would break the unique key. A reaction stored before the emojis were qualified, {@code ❤} for
     * {@code ❤️}, is the same reaction: the toggle removes it.
     *
     * @throws ApiException when the string is not an emoji
     */
    @Transactional
    public CommentReactionsResponse toggle(SourceKind kind, Long messageId, Long userId, String rawEmoji) {
        String emoji = requireEmoji(rawEmoji);

        userDirectory.lockWriter(userId);

        List<CommentReactionEntity> same = reactionsOf(kind, messageId, userId, emoji);

        if (same.isEmpty()) {
            policy.record(userId, CommunityPolicyService.Action.REACTION);
            reactionRepository.save(new CommentReactionEntity(kind, messageId, userId, emoji));
        } else {
            policy.recordWithdrawal(userId, CommunityPolicyService.Action.REACTION);
            reactionRepository.deleteAll(same);
        }

        reactionRepository.flush();

        return current(kind, messageId, userId);
    }

    /**
     * The reactions of these messages, by message id: a message without reaction has no entry.
     *
     * @param currentUserId the reader whose own reactions are marked, or null for an anonymous reader
     * @param hidden the members whose reactions the reader does not see, nor counts
     */
    @Transactional(readOnly = true)
    public Map<Long, CommentReactionsResponse> summarize(
            SourceKind kind, Collection<Long> messageIds, @Nullable Long currentUserId,
            HiddenMembersProjection hidden) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, List<CommentReactionEntity>> reactionsByMessage =
                reactionRepository.findBySourceKindAndSourceIdIn(kind, messageIds).stream()
                        .filter(reaction -> !hidden.hides(reaction.getUserId()))
                        .collect(Collectors.groupingBy(
                                CommentReactionEntity::getSourceId, LinkedHashMap::new, Collectors.toList()));

        Map<Long, CommentReactionsResponse> summaries = new LinkedHashMap<>();
        reactionsByMessage.forEach((messageId, reactions) ->
                summaries.put(messageId, summaryOf(messageId, reactions, currentUserId)));
        return summaries;
    }

    /** Deletes the reactions of messages being deleted: no foreign key ties them to the message. */
    @Transactional
    public void deleteFor(SourceKind kind, Collection<Long> messageIds) {
        if (!messageIds.isEmpty()) {
            reactionRepository.deleteBySourceKindAndSourceIdIn(kind, messageIds);
        }
    }

    private static String requireEmoji(String rawEmoji) {
        return EmojiValidator.sanitize(rawEmoji).orElseThrow(() -> new ApiException(DiscussionErrorKind.INVALID_EMOJI));
    }

    private List<CommentReactionEntity> reactionsOf(SourceKind kind, Long messageId, Long userId, String emoji) {
        return reactionRepository.findBySourceKindAndSourceIdAndUserId(kind, messageId, userId).stream()
                .filter(reaction -> emoji.equals(qualified(reaction.getEmoji())))
                .toList();
    }

    /**
     * The emoji of a stored reaction as the validator qualifies it today: rows stored before may hold {@code ❤} for
     * {@code ❤️}, and count as the same emoji. A stored string the validator no longer accepts stays as it is.
     */
    private static String qualified(String stored) {
        return EmojiValidator.sanitize(stored).orElse(stored);
    }

    // The sort is stable: emoji used as often keep the order they first appeared in, the same from one call to the
    // next for the same rows. A reader counts once per emoji, whichever forms of it their rows hold.
    private static CommentReactionsResponse summaryOf(
            Long messageId, List<CommentReactionEntity> reactions, @Nullable Long currentUserId) {
        Map<String, Long> countsByEmoji = reactions.stream()
                .collect(Collectors.groupingBy(
                        reaction -> qualified(reaction.getEmoji()), LinkedHashMap::new,
                        Collectors.collectingAndThen(
                                Collectors.mapping(CommentReactionEntity::getUserId, Collectors.toSet()),
                                readers -> (long) readers.size())));
        List<EmojiTallyResponse> tallies = countsByEmoji.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> new EmojiTallyResponse(entry.getKey(), entry.getValue()))
                .toList();

        List<String> mine = reactions.stream()
                .filter(reaction -> reaction.getUserId().equals(currentUserId))
                .map(reaction -> qualified(reaction.getEmoji()))
                .distinct()
                .toList();
        return new CommentReactionsResponse(messageId, tallies, mine);
    }
}
