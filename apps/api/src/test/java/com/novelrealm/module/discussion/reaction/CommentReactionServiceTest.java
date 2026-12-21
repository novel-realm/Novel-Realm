package com.novelrealm.module.discussion.reaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

@DataJpaTest
@Import({PostgresContainerConfiguration.class, com.novelrealm.module.account.directory.CommunityPolicyService.class, CommentReactionService.class, UserDirectoryService.class})
class CommentReactionServiceTest {

    private static final long MESSAGE_ID = 7L;
    private static final long OTHER_MESSAGE_ID = 8L;
    private static final String FIRE = "🔥";
    private static final String HEART = "❤️";
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private CommentReactionService reactions;

    @Test
    void aSecondTouchOfTheSameEmojiRemovesIt() {
        long alice = reader("alice");

        CommentReactionsResponse put = reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FIRE);
        CommentReactionsResponse removed = reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FIRE);

        assertThat(put).isEqualTo(new CommentReactionsResponse(
                MESSAGE_ID, List.of(new EmojiTallyResponse(FIRE, 1)), List.of(FIRE)));
        assertThat(removed).isEqualTo(new CommentReactionsResponse(MESSAGE_ID, List.of(), List.of()));
    }

    @Test
    void sortsTheEmojiByCountAndMarksTheReaderOwn() {
        long alice = reader("alice");
        long bob = reader("bob");
        reactions.toggle(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, alice, HEART);
        reactions.toggle(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, alice, FIRE);
        reactions.toggle(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, bob, FIRE);

        Map<Long, CommentReactionsResponse> summaries =
                reactions.summarize(SourceKind.PASSAGE_COMMENT, List.of(MESSAGE_ID, OTHER_MESSAGE_ID), bob, NOBODY);

        assertThat(summaries).containsOnlyKeys(MESSAGE_ID);
        CommentReactionsResponse summary = Objects.requireNonNull(summaries.get(MESSAGE_ID));
        assertThat(summary.reactions())
                .containsExactly(new EmojiTallyResponse(FIRE, 2), new EmojiTallyResponse(HEART, 1));
        assertThat(summary.myReactions()).containsExactly(FIRE);
    }

    @Test
    void anAnonymousReaderOwnsNoReaction() {
        long alice = reader("alice");
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FIRE);

        CommentReactionsResponse summary = Objects.requireNonNull(reactions
                .summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), null, NOBODY)
                .get(MESSAGE_ID));

        assertThat(summary.myReactions()).isEmpty();
        assertThat(summary.reactions()).containsExactly(new EmojiTallyResponse(FIRE, 1));
    }

    @Test
    void answersAToggleWithoutTheReactionsOfAMemberTheReaderBlocked() {
        long alice = reader("alice");
        long bob = reader("bob");
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, bob, FIRE);
        block(alice, bob);

        CommentReactionsResponse after = reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FIRE);
        CommentReactionsResponse summary = Objects.requireNonNull(reactions
                .summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), null, NOBODY)
                .get(MESSAGE_ID));

        assertThat(after).isEqualTo(new CommentReactionsResponse(
                MESSAGE_ID, List.of(new EmojiTallyResponse(FIRE, 1)), List.of(FIRE)));
        assertThat(summary.reactions()).containsExactly(new EmojiTallyResponse(FIRE, 2));
    }

    @Test
    void aHeartStoredWithoutItsSelectorCountsAsTheQualifiedOneAndItsToggleRemovesIt() {
        long alice = reader("alice");
        long bob = reader("bob");
        entities.persist(new CommentReactionEntity(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, "\u2764"));
        entities.persist(new CommentReactionEntity(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, HEART));
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, bob, HEART);

        CommentReactionsResponse before = Objects.requireNonNull(reactions
                .summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), alice, NOBODY)
                .get(MESSAGE_ID));
        CommentReactionsResponse after = reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, "\u2764");

        assertThat(before).isEqualTo(new CommentReactionsResponse(
                MESSAGE_ID, List.of(new EmojiTallyResponse(HEART, 2)), List.of(HEART)));
        assertThat(after).isEqualTo(new CommentReactionsResponse(
                MESSAGE_ID, List.of(new EmojiTallyResponse(HEART, 1)), List.of()));
    }

    @Test
    void refusesAStringThatIsNotAnEmoji() {
        long alice = reader("alice");

        assertThatThrownBy(() -> reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, "lol"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.INVALID_EMOJI);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void deletesTheReactionsOfDeletedMessagesOfThatKindOnly() {
        long alice = reader("alice");
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, FIRE);
        reactions.toggle(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, alice, FIRE);

        reactions.deleteFor(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID));

        assertThat(reactions.summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), alice, NOBODY)).isEmpty();
        assertThat(reactions.summarize(SourceKind.PASSAGE_COMMENT, List.of(MESSAGE_ID), alice, NOBODY))
                .containsOnlyKeys(MESSAGE_ID);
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
