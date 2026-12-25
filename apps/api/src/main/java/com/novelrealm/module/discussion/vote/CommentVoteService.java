package com.novelrealm.module.discussion.vote;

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
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

/**
 * The votes on the discussion messages, one per reader and message. The module that owns the message checks that it
 * exists before calling.
 */
@Service
public class CommentVoteService {

    private final CommentVoteRepository voteRepository;
    private final UserDirectoryService userDirectory;

    private final CommunityPolicyService policy;

    CommentVoteService(CommunityPolicyService policy,
            CommentVoteRepository voteRepository, UserDirectoryService userDirectory) {
        this.policy = policy;
        this.voteRepository = voteRepository;
        this.userDirectory = userDirectory;
    }

    /**
     * Whether the user already votes this way on the message.
     *
     * @throws ApiException when the value is neither 1 nor -1
     */
    @Transactional(readOnly = true)
    public boolean holds(SourceKind kind, Long messageId, Long userId, int value) {
        short wanted = requireType(value).value();

        return voteRepository.findBySourceKindAndSourceIdAndUserId(kind, messageId, userId)
                .filter(vote -> vote.getValue() == wanted)
                .isPresent();
    }

    @Transactional(readOnly = true)
    public CommentVotesResponse current(SourceKind kind, Long messageId, Long userId) {
        return summarize(kind, List.of(messageId), userId, userDirectory.hiddenFrom(userId))
                .getOrDefault(messageId, CommentVotesResponse.none(messageId));
    }

    /**
     * Votes on the message, removes the vote when the user votes the same way again, switches it otherwise, and
     * returns the votes after it. The votes of one reader run one after the other: two at once would both find no vote,
     * and the second insert would break the unique key.
     *
     * @throws ApiException when the value is neither 1 nor -1
     */
    @Transactional
    public CommentVotesResponse vote(SourceKind kind, Long messageId, Long userId, int value) {
        VoteType type = requireType(value);

        userDirectory.lockWriter(userId);

        voteRepository.findBySourceKindAndSourceIdAndUserId(kind, messageId, userId)
                .ifPresentOrElse(
                        existing -> revote(existing, type),
                        () -> cast(new CommentVoteEntity(kind, messageId, userId, type.value())));
        voteRepository.flush();

        return current(kind, messageId, userId);
    }

    /**
     * The votes of these messages, by message id: a message without vote has no entry.
     *
     * @param currentUserId the reader whose own vote is returned, or null for an anonymous reader
     * @param hidden the members whose votes the reader does not count
     */
    @Transactional(readOnly = true)
    public Map<Long, CommentVotesResponse> summarize(
            SourceKind kind, Collection<Long> messageIds, @Nullable Long currentUserId,
            HiddenMembersProjection hidden) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, List<CommentVoteEntity>> votesByMessage =
                voteRepository.findBySourceKindAndSourceIdIn(kind, messageIds).stream()
                        .filter(vote -> !hidden.hides(vote.getUserId()))
                        .collect(Collectors.groupingBy(
                                CommentVoteEntity::getSourceId, LinkedHashMap::new, Collectors.toList()));

        Map<Long, CommentVotesResponse> summaries = new LinkedHashMap<>();
        votesByMessage.forEach((messageId, votes) ->
                summaries.put(messageId, summaryOf(messageId, votes, currentUserId)));
        return summaries;
    }

    /** Deletes the votes of messages being deleted: no foreign key ties them to the message. */
    @Transactional
    public void deleteFor(SourceKind kind, Collection<Long> messageIds) {
        if (!messageIds.isEmpty()) {
            voteRepository.deleteBySourceKindAndSourceIdIn(kind, messageIds);
        }
    }

    private static VoteType requireType(int value) {
        return VoteType.of(value).orElseThrow(() -> new ApiException(DiscussionErrorKind.INVALID_VOTE));
    }

    private void cast(CommentVoteEntity vote) {
        policy.record(vote.getUserId(), CommunityPolicyService.Action.REACTION);
        voteRepository.save(vote);
    }

    private void revote(CommentVoteEntity existing, VoteType type) {
        if (existing.getValue() == type.value()) {
            policy.recordWithdrawal(existing.getUserId(), CommunityPolicyService.Action.REACTION);
            voteRepository.delete(existing);
        } else {
            policy.record(existing.getUserId(), CommunityPolicyService.Action.REACTION);
            existing.setValue(type.value());
        }
    }

    private static CommentVotesResponse summaryOf(
            Long messageId, List<CommentVoteEntity> votes, @Nullable Long currentUserId) {
        long likes = votes.stream()
                .filter(vote -> vote.getValue() == VoteType.FOR.value())
                .count();
        int myVote = votes.stream()
                .filter(vote -> vote.getUserId().equals(currentUserId))
                .findFirst()
                .map(vote -> (int) vote.getValue())
                .orElse(0);
        return new CommentVotesResponse(messageId, likes, votes.size() - likes, myVote);
    }
}
