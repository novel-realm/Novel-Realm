package com.novelrealm.module.discussion.feedback;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.CommentProjection;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;

/** One batch per kind of feedback for all the comments and replies of a page. */
@Service
public class CommentSummaryService {

    private final UserDirectoryService userDirectory;
    private final MentionService mentions;
    private final CommentReactionService reactions;
    private final CommentVoteService votes;

    public CommentSummaryService(UserDirectoryService userDirectory, MentionService mentions,
            CommentReactionService reactions, CommentVoteService votes) {
        this.userDirectory = userDirectory;
        this.mentions = mentions;
        this.reactions = reactions;
        this.votes = votes;
    }

    public Feedback load(SourceKind kind, List<? extends CommentProjection> comments, @Nullable Long readerId,
            HiddenMembersProjection hidden) {
        List<Long> ids = comments.stream().map(CommentProjection::getId).toList();
        List<Long> authors = comments.stream().map(CommentProjection::getUserId).distinct().toList();

        return new Feedback(readerId, userDirectory.cardsByIds(authors), mentions.mentionsOf(kind, ids, readerId),
                reactions.summarize(kind, ids, readerId, hidden), votes.summarize(kind, ids, readerId, hidden));
    }

    public record Feedback(
            @Nullable Long readerId,
            Map<Long, UserCardProjection> authors,
            Map<Long, List<MentionResponse>> mentions,
            Map<Long, CommentReactionsResponse> reactions,
            Map<Long, CommentVotesResponse> votes) {

        /** A new comment already has its author and mentions, and has no votes or reactions yet. */
        public static Feedback posted(Long id, UserCardProjection author, List<MentionResponse> kept) {
            return new Feedback(author.id(), Map.of(author.id(), author), Map.of(id, kept), Map.of(), Map.of());
        }

        /** An author who disappeared between the two reads has no public identity left to show. */
        public Summary of(CommentProjection comment) {
            Long id = comment.getId();
            UserCardProjection author = authors.get(comment.getUserId());

            return new Summary(author == null ? null : author.pseudo(), author == null ? null : author.avatarUrl(),
                    author == null || author.deleted(), comment.getUserId().equals(readerId),
                    mentions.getOrDefault(id, List.of()), reactions.getOrDefault(id, CommentReactionsResponse.none(id)),
                    votes.getOrDefault(id, CommentVotesResponse.none(id)));
        }
    }

    public record Summary(@Nullable String pseudo, @Nullable String avatarUrl, boolean deletedAuthor, boolean mine,
            List<MentionResponse> mentions, CommentReactionsResponse reactions, CommentVotesResponse votes) {
    }
}
