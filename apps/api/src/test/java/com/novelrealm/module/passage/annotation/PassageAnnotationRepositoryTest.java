package com.novelrealm.module.passage.annotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.CommentTallyProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.ReactionTallyProjection;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class PassageAnnotationRepositoryTest {

    private static final String HEART = "❤️";
    private static final String FIRE = "🔥";
    /** The heart as stored before the emojis were qualified, without its emoji presentation selector. */
    private static final String BARE_HEART = "\u2764";
    private static final Collection<Long> NOBODY = HiddenMembersProjection.none().asParameter();

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private PassageAnnotationRepository annotations;

    private long reader;
    private long other;
    private Anchor anchor;
    private Anchor moved;

    @BeforeEach
    void seed() {
        reader = user("reader");
        other = user("other");
        long chapter = chapter();
        anchor = new Anchor(chapter, 2, "hash-a", null, null);
        moved = new Anchor(chapter, 2, "hash-b", null, null);
    }

    @Test
    void talliesTheReactionsOfAChapterByPassageAndEmojiWithTheReadersOwn() {
        entities.persist(PassageAnnotationEntity.reaction(reader, anchor, HEART));
        entities.persist(PassageAnnotationEntity.reaction(other, anchor, HEART));
        entities.persist(PassageAnnotationEntity.reaction(other, anchor, FIRE));
        entities.persist(PassageAnnotationEntity.reaction(other, moved, HEART));
        entities.persist(PassageAnnotationEntity.comment(other, anchor, null, "Not a reaction"));
        entities.flush();

        List<ReactionTallyProjection> tallies = annotations.tallyReactions(anchor.chapterId(), reader, NOBODY);

        assertThat(tallies)
                .extracting(ReactionTallyProjection::getTextHash, ReactionTallyProjection::getEmoji,
                        ReactionTallyProjection::getTotal, ReactionTallyProjection::getMine)
                .containsExactlyInAnyOrder(
                        tuple("hash-a", HEART, 2L, 1L),
                        tuple("hash-a", FIRE, 1L, 0L),
                        tuple("hash-b", HEART, 1L, 0L));
    }

    @Test
    void talliesTheCommentsOfAChapterByPassage() {
        entities.persist(PassageAnnotationEntity.comment(reader, anchor, null, "One"));
        entities.persist(PassageAnnotationEntity.comment(other, anchor, null, "Two"));
        entities.persist(PassageAnnotationEntity.comment(other, moved, null, "Three"));
        entities.persist(PassageAnnotationEntity.reaction(other, anchor, HEART));
        entities.flush();

        List<CommentTallyProjection> tallies = annotations.tallyComments(anchor.chapterId(), NOBODY, NOBODY);

        assertThat(tallies)
                .extracting(CommentTallyProjection::getBlockIndex, CommentTallyProjection::getTextHash,
                        CommentTallyProjection::getTotal)
                .containsExactlyInAnyOrder(tuple(2, "hash-a", 2L), tuple(2, "hash-b", 1L));
    }

    @Test
    void talliesApartTheAnchorsOfOneTextWithOtherNeighbours() {
        Anchor withNeighbours = new Anchor(anchor.chapterId(), 5, "hash-a", "hash-p", "hash-n");
        entities.persist(PassageAnnotationEntity.reaction(reader, withNeighbours, HEART));
        entities.persist(PassageAnnotationEntity.reaction(other, withNeighbours, HEART));
        entities.persist(PassageAnnotationEntity.reaction(other, anchor, HEART));
        entities.persist(PassageAnnotationEntity.comment(other, withNeighbours, null, "With neighbours"));
        entities.persist(PassageAnnotationEntity.comment(other, anchor, null, "Written before"));
        entities.flush();

        List<ReactionTallyProjection> reactions = annotations.tallyReactions(anchor.chapterId(), reader, NOBODY);
        List<CommentTallyProjection> comments = annotations.tallyComments(anchor.chapterId(), NOBODY, NOBODY);

        assertThat(reactions).extracting(ReactionTallyProjection::getPrevHash, ReactionTallyProjection::getNextHash,
                        ReactionTallyProjection::getTotal, ReactionTallyProjection::getMine)
                .containsExactlyInAnyOrder(tuple("hash-p", "hash-n", 2L, 1L), tuple(null, null, 1L, 0L));
        assertThat(comments).extracting(CommentTallyProjection::getPrevHash, CommentTallyProjection::getNextHash,
                        CommentTallyProjection::getTotal)
                .containsExactlyInAnyOrder(tuple("hash-p", "hash-n", 1L), tuple(null, null, 1L));
    }

    @Test
    void fillsOnceTheNeighboursOfEveryAnnotationWrittenBeforeThem() {
        PassageAnnotationEntity comment = persisted(PassageAnnotationEntity.comment(other, anchor, null, "Before"));
        PassageAnnotationEntity reaction = persisted(PassageAnnotationEntity.reaction(other, anchor, HEART));
        persisted(PassageAnnotationEntity.comment(other, new Anchor(anchor.chapterId(), 3, "hash-c", "hash-a", null),
                null, "After"));
        PassageAnnotationEntity quote =
                persisted(PassageAnnotationEntity.quote(reader, anchor, new Quotation(0, 4, "Text", null)));

        assertThat(annotations.findChaptersAwaitingNeighbours()).contains(anchor.chapterId());
        assertThat(annotations.findAwaitingNeighbours(anchor.chapterId())).extracting(PassageAnnotationEntity::getId)
                .containsExactlyInAnyOrder(comment.getId(), reaction.getId(), quote.getId());
        assertThat(annotations.fillNeighbours(comment.getId(), null, "hash-n", "The block")).isEqualTo(1);
        assertThat(annotations.fillNeighbours(comment.getId(), "hash-p", "hash-n", "Again")).isZero();
        assertThat(annotations.fillNeighbours(reaction.getId(), "hash-p", null, null)).isEqualTo(1);
        assertThat(annotations.fillNeighbours(quote.getId(), "hash-p", "hash-n", null)).isEqualTo(1);
        assertThat(annotations.findChaptersAwaitingNeighbours()).doesNotContain(anchor.chapterId());
    }

    @Test
    void opensTheSpoilerGateToTheAuthorAndKeepsAMarkedCommentClosedToAnotherReader() {
        PassageAnnotationEntity marked = PassageAnnotationEntity.comment(other, anchor, null, "Marked");
        marked.markSpoiler(true);
        persisted(marked);
        PassageAnnotationEntity unmarked = persisted(PassageAnnotationEntity.comment(other, anchor, null, "Open"));

        assertThat(annotations.isSpoilerOpen(marked.getId(), reader)).isFalse();
        assertThat(annotations.isSpoilerOpen(marked.getId(), other)).isTrue();
        assertThat(annotations.isSpoilerOpen(unmarked.getId(), reader)).isTrue();
    }

    @Test
    void findsTheThreadOfAPassageByTextHashOldestFirst() {
        PassageAnnotationEntity root = persisted(PassageAnnotationEntity.comment(reader, anchor, null, "Root"));
        PassageAnnotationEntity reply = persisted(PassageAnnotationEntity.comment(other, anchor, root, "Reply"));
        persisted(PassageAnnotationEntity.comment(other, moved, null, "Elsewhere"));
        persisted(PassageAnnotationEntity.reaction(other, anchor, HEART));

        List<PassageAnnotationEntity> thread = annotations.findThread(anchor.chapterId(), anchor.textHash(), NOBODY, NOBODY);

        assertThat(thread).extracting(PassageAnnotationEntity::getId).containsExactly(root.getId(), reply.getId());
    }

    @Test
    void leavesOutTheReactionsAndCommentsOfHiddenMembersAndTheRepliesUnderTheirRoots() {
        entities.persist(PassageAnnotationEntity.reaction(reader, anchor, HEART));
        entities.persist(PassageAnnotationEntity.reaction(other, anchor, HEART));
        PassageAnnotationEntity hiddenRoot = persisted(PassageAnnotationEntity.comment(other, anchor, null, "Hidden"));
        entities.persist(PassageAnnotationEntity.comment(reader, anchor, hiddenRoot, "Reply under it"));
        entities.persist(PassageAnnotationEntity.comment(reader, moved, null, "Seen"));
        entities.flush();
        List<Long> hidden = List.of(other);

        List<ReactionTallyProjection> reactions = annotations.tallyReactions(anchor.chapterId(), reader, hidden);
        List<CommentTallyProjection> comments = annotations.tallyComments(anchor.chapterId(), hidden, NOBODY);

        assertThat(reactions).extracting(ReactionTallyProjection::getEmoji, ReactionTallyProjection::getTotal)
                .containsExactly(tuple(HEART, 1L));
        assertThat(comments).extracting(CommentTallyProjection::getTextHash, CommentTallyProjection::getTotal)
                .containsExactly(tuple("hash-b", 1L));
    }

    @Test
    void leavesOutOfAThreadTheRootOfAHiddenMemberWithItsRepliesAndTheHiddenReplies() {
        PassageAnnotationEntity hiddenRoot = persisted(PassageAnnotationEntity.comment(other, anchor, null, "Hidden"));
        persisted(PassageAnnotationEntity.comment(reader, anchor, hiddenRoot, "Reply under it"));
        PassageAnnotationEntity root = persisted(PassageAnnotationEntity.comment(reader, anchor, null, "Root"));
        persisted(PassageAnnotationEntity.comment(other, anchor, root, "Hidden reply"));
        PassageAnnotationEntity reply = persisted(PassageAnnotationEntity.comment(reader, anchor, root, "Reply"));

        List<PassageAnnotationEntity> thread =
                annotations.findThread(anchor.chapterId(), anchor.textHash(), List.of(other), NOBODY);

        assertThat(thread).extracting(PassageAnnotationEntity::getId).containsExactly(root.getId(), reply.getId());
    }

    @Test
    void findsTheReactionsOfTheReaderOnEveryBlockHoldingTheText() {
        PassageAnnotationEntity mine = persisted(PassageAnnotationEntity.reaction(reader, anchor, HEART));
        PassageAnnotationEntity onTheTwin = persisted(PassageAnnotationEntity.reaction(reader, twin(anchor), HEART));
        PassageAnnotationEntity anotherEmoji = persisted(PassageAnnotationEntity.reaction(reader, anchor, FIRE));
        persisted(PassageAnnotationEntity.reaction(other, anchor, HEART));
        persisted(PassageAnnotationEntity.comment(reader, anchor, null, "Not a reaction"));

        assertThat(annotations.findReactions(anchor, reader)).extracting(PassageAnnotationEntity::getId)
                .containsExactlyInAnyOrder(mine.getId(), onTheTwin.getId(), anotherEmoji.getId());
        assertThat(annotations.findReactions(moved, reader)).isEmpty();
    }

    @Test
    void refusesTheSameReactionOfTheReaderTwiceOnOneAnchor() {
        persisted(PassageAnnotationEntity.reaction(reader, anchor, HEART));
        persisted(PassageAnnotationEntity.reaction(reader, twin(anchor), HEART));
        persisted(PassageAnnotationEntity.reaction(reader, anchor, FIRE));
        persisted(PassageAnnotationEntity.reaction(other, anchor, HEART));

        assertThatThrownBy(() -> annotations.saveAndFlush(PassageAnnotationEntity.reaction(reader, anchor, HEART)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesTheBareFormOfAReactionTheReaderHolds() {
        persisted(PassageAnnotationEntity.reaction(reader, anchor, HEART));

        assertThatThrownBy(() -> annotations.saveAndFlush(PassageAnnotationEntity.reaction(reader, anchor, BARE_HEART)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aDeletedRootKeepsOnlyItsVisibleRepliesAndLeavesTheCommentCounts() {
        PassageAnnotationEntity root = persisted(PassageAnnotationEntity.comment(reader, anchor, null, "Root"));
        PassageAnnotationEntity reply = persisted(PassageAnnotationEntity.comment(other, anchor, root, "Reply"));
        root.softDelete();
        entities.flush();
        entities.clear();

        assertThat(annotations.findThread(anchor.chapterId(), anchor.textHash(), NOBODY, NOBODY))
                .extracting(PassageAnnotationEntity::getId).containsExactly(root.getId(), reply.getId());
        assertThat(annotations.findThread(anchor.chapterId(), anchor.textHash(), List.of(other), NOBODY)).isEmpty();
        assertThat(annotations.tallyComments(anchor.chapterId(), NOBODY, NOBODY))
                .extracting(CommentTallyProjection::getTotal).containsExactly(1L);
        assertThat(annotations.countByUserIdAndKindAndDeletedAtIsNull(reader, PassageAnnotationKind.COMMENT)).isZero();

        annotations.findForInteractionByIdAndKind(reply.getId(), PassageAnnotationKind.COMMENT)
                .orElseThrow().softDelete();
        entities.flush();
        entities.clear();

        assertThat(annotations.findThread(anchor.chapterId(), anchor.textHash(), NOBODY, NOBODY)).isEmpty();
        assertThat(annotations.tallyComments(anchor.chapterId(), NOBODY, NOBODY)).isEmpty();
    }

    /** The same text further down the chapter, as a repeated scene separator. */
    private static Anchor twin(Anchor anchor) {
        return new Anchor(anchor.chapterId(), anchor.blockIndex() + 10, anchor.textHash(), null, null);
    }

    private PassageAnnotationEntity persisted(PassageAnnotationEntity annotation) {
        return entities.persistAndFlush(annotation);
    }

    private long user(String pseudo) {
        return ((Number) entities.getEntityManager().createNativeQuery("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :pseudo || '@example.com', 'LOCAL', now(), now()) RETURNING id
                        """)
                .setParameter("pseudo", pseudo)
                .getSingleResult()).longValue();
    }

    private long chapter() {
        return ((Number) entities.getEntityManager().createNativeQuery("""
                        WITH novel AS (
                            INSERT INTO novels (title, author, created_at, updated_at)
                            VALUES ('Title', 'Author', now(), now()) RETURNING id),
                        edition AS (
                            INSERT INTO novel_editions (novel_id, source, address, language)
                            SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id, id)
                        INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                        SELECT novel_id, id, 1, 'Chapter', now(), '/c/1' FROM edition RETURNING id
                        """)
                .getSingleResult()).longValue();
    }
}
