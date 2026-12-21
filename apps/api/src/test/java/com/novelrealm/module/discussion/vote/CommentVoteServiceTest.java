package com.novelrealm.module.discussion.vote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

@DataJpaTest
@Import({PostgresContainerConfiguration.class, CommunityPolicyService.class, CommentVoteService.class, UserDirectoryService.class})
class CommentVoteServiceTest {

    private static final long MESSAGE_ID = 7L;
    private static final int FOR = 1;
    private static final int AGAINST = -1;
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private CommentVoteService votes;

    @Test
    void aFirstVoteCountsAndIsTheReaderOwn() {
        long alice = reader("alice");

        CommentVotesResponse response = votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FOR);

        assertThat(response).isEqualTo(new CommentVotesResponse(MESSAGE_ID, 1, 0, FOR));
    }

    @Test
    void votingTheSameWayAgainRemovesTheVote() {
        long alice = reader("alice");
        votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, AGAINST);

        CommentVotesResponse response = votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, AGAINST);

        assertThat(response).isEqualTo(new CommentVotesResponse(MESSAGE_ID, 0, 0, 0));
    }

    @Test
    void votingTheOtherWaySwitchesTheVote() {
        long alice = reader("alice");
        long bob = reader("bob");
        votes.vote(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, bob, FOR);
        votes.vote(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, alice, FOR);

        CommentVotesResponse response = votes.vote(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, alice, AGAINST);

        assertThat(response).isEqualTo(new CommentVotesResponse(MESSAGE_ID, 1, 1, AGAINST));
    }

    @Test
    void anAnonymousReaderHasNoVote() {
        long alice = reader("alice");
        votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FOR);

        assertThat(votes.summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), null, NOBODY))
                .containsEntry(MESSAGE_ID, new CommentVotesResponse(MESSAGE_ID, 1, 0, 0));
    }

    @Test
    void answersAVoteWithoutTheVotesOfAMemberWhoBlockedTheReader() {
        long alice = reader("alice");
        long bob = reader("bob");
        votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, bob, AGAINST);
        block(bob, alice);

        CommentVotesResponse after = votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FOR);

        assertThat(after).isEqualTo(new CommentVotesResponse(MESSAGE_ID, 1, 0, FOR));
        assertThat(votes.summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), null, NOBODY))
                .containsEntry(MESSAGE_ID, new CommentVotesResponse(MESSAGE_ID, 1, 1, 0));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, -2})
    void refusesAValueOtherThanForOrAgainst(int value) {
        long alice = reader("alice");

        assertThatThrownBy(() -> votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, value))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.INVALID_VOTE);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void deletesTheVotesOfDeletedMessages() {
        long alice = reader("alice");
        votes.vote(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FOR);

        votes.deleteFor(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID));

        assertThat(votes.summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), alice, NOBODY)).isEmpty();
    }

    private long reader(String pseudo) {
        return ((Number) entities.getEntityManager()
                .createNativeQuery("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                        """)
                .setParameter("pseudo", pseudo)
                .setParameter("email", pseudo + "@example.com")
                .getSingleResult()).longValue();
    }

    private void block(long owner, long member) {
        entities.getEntityManager()
                .createNativeQuery(
                        "INSERT INTO social_restriction (owner_id, member_id, kind) VALUES (:owner, :member, 'BLOCK')")
                .setParameter("owner", owner)
                .setParameter("member", member)
                .executeUpdate();
    }
}
