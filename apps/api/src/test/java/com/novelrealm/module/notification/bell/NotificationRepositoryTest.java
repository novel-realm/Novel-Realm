package com.novelrealm.module.notification.bell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.sql.DataSource;

import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.bell.NotificationRepository.ChapterTitleProjection;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class NotificationRepositoryTest {

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 10);

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private DataSource dataSource;

    private long recipient;
    private long other;
    private long actor;
    private long novel;
    private long chapter;

    @BeforeEach
    void seed() {
        recipient = reader("recipient");
        other = reader("other");
        actor = reader("actor");
        novel = insertNovel();
        chapter = insertChapter(3, "Le pont");
    }

    @Test
    void listsTheBellOfItsUserLatestFirst() {
        long older = notify(recipient);
        long newer = notify(recipient);
        notify(other);

        List<NotificationEntity> bell = notifications.findForUser(recipient, false, FIRST_PAGE).getContent();

        assertThat(bell).extracting(NotificationEntity::getId).containsExactly(newer, older);
    }

    @Test
    void listsAfterASeqOnlyWhatCameSinceOldestFirst() {
        long seen = notify(recipient);
        long fresh = notify(recipient);
        long fresher = notify(recipient);
        long seenSeq = found(seen).getSeq();

        List<NotificationEntity> bell = notifications.findForUserAfter(recipient, seenSeq, false, FIRST_PAGE)
                .getContent();

        assertThat(bell).extracting(NotificationEntity::getId).containsExactly(fresh, fresher);
    }

    @Test
    void theLatestSeqOfABellIsThatOfItsNewestNotificationAndZeroForAnEmptyBell() {
        notify(recipient);
        long newest = notify(recipient);
        notify(other);

        assertThat(notifications.findLatestSeq(recipient))
                .isEqualTo(found(newest).getSeq());
        assertThat(notifications.findLatestSeq(actor)).isZero();
    }

    @Test
    void renewsTheUnreadReactionGroupOfAMessageUnderItsLatestReactorWithANewSeq() {
        long group = react(recipient);
        long seqBefore = found(group).getSeq();

        assertThat(notifications.findOpenReactionGroup(recipient, "CHAPTER_COMMENT", 1L)).contains(group);
        notifications.renewReactionGroup(group, other);

        NotificationEntity renewed = found(group);
        assertThat(renewed.getActorId()).isEqualTo(other);
        assertThat(renewed.getSeq()).isGreaterThan(seqBefore);
    }

    @Test
    void aGroupOnceReadIsNoLongerOpen() {
        long group = react(recipient);
        found(group).markRead();
        entities.flush();

        assertThat(notifications.findOpenReactionGroup(recipient, "CHAPTER_COMMENT", 1L)).isEmpty();
        assertThat(notifications.findOpenReactionGroup(other, "CHAPTER_COMMENT", 1L)).isEmpty();
    }

    @Test
    void aGroupTakesEveryGestureOfAReactorOnceAndCountsThePeople() {
        long group = react(recipient);
        put(other, "🔥");
        put(other, "😭");
        vote(other, 1);

        notifications.linkReactions(group, "CHAPTER_COMMENT", 1L, other);

        assertThat(notifications.findShownActors(List.of(group))).singleElement().satisfies(shown -> {
            assertThat(shown.getActorId()).isEqualTo(actor);
            assertThat(shown.getPeople()).isEqualTo(2);
        });
    }

    @Test
    void aGroupLeavesTheBellWithItsLastReactionAndAVoteTurnedAgainstIsNone() {
        long group = react(recipient);
        vote(other, 1);
        notifications.linkReactions(group, "CHAPTER_COMMENT", 1L, other);
        nativeQuery("DELETE FROM comment_reaction WHERE user_id = :user", Map.of("user", actor)).executeUpdate();
        notifications.deleteEmptyReactionGroups("CHAPTER_COMMENT", 1L);
        assertThat(notifications.findShownActors(List.of(group))).extracting(shown -> shown.getActorId())
                .containsExactly(other);

        nativeQuery("UPDATE comment_vote SET value = -1 WHERE user_id = :user", Map.of("user", other)).executeUpdate();
        assertThat(notifications.countByUserIdAndReadFalse(recipient)).isZero();
        notifications.unlinkVoteAgainst("CHAPTER_COMMENT", 1L, other);
        notifications.deleteEmptyReactionGroups("CHAPTER_COMMENT", 1L);

        assertThat(notifications.announcedReactions("CHAPTER_COMMENT", 1L)).isFalse();
    }

    @Test
    void locksTheBellOfAUserUntilTheEndOfTheTransaction() throws SQLException {
        notifications.lockBellOf(recipient);

        assertThat(tryLockFromAnotherConnection(recipient)).isFalse();
        assertThat(tryLockFromAnotherConnection(other)).isTrue();
    }

    @Test
    void listsTheUnreadOnlyWhenAsked() {
        long read = notify(recipient);
        long unread = notify(recipient);
        found(read).markRead();
        entities.flush();

        assertThat(notifications.findForUser(recipient, true, FIRST_PAGE).getContent())
                .extracting(NotificationEntity::getId).containsExactly(unread);
        assertThat(notifications.findForUser(recipient, true, FIRST_PAGE).getTotalElements()).isEqualTo(1);
        assertThat(notifications.countByUserIdAndReadFalse(recipient)).isEqualTo(1);
    }

    @Test
    void marksAllTheBellOfItsUserRead() {
        notify(recipient);
        notify(recipient);
        notify(other);

        int marked = notifications.markAllRead(recipient);

        assertThat(marked).isEqualTo(2);
        assertThat(notifications.countByUserIdAndReadFalse(recipient)).isZero();
        assertThat(notifications.countByUserIdAndReadFalse(other)).isEqualTo(1);
    }

    @Test
    void aVisibleMessageConsumesEveryMatchingRowOnlyForItsRecipientAndSourceKind() {
        long reply = notify(recipient);
        long group = react(recipient);
        long foreign = notify(other);
        MessagePostedEvent passage = new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, 1L, actor, chapter, 0, "Hi");
        long mention = entities.persistAndFlush(new NotificationEntity(NotificationType.MENTION, recipient, novel, passage)).getId();
        List<Long> posted = List.of(reply, group, foreign, mention, -1L);

        assertThat(notifications.markCommentRead(recipient, SourceKind.CHAPTER_COMMENT, 1L)).isEqualTo(2);
        assertThat(notifications.markCommentRead(recipient, SourceKind.CHAPTER_COMMENT, 1L)).isZero();
        assertThat(notifications.findUnreadIds(recipient, posted)).containsExactly(mention);
        assertThat(notifications.findUnreadIds(other, posted)).containsExactly(foreign);
    }

    @Test
    void findsANotificationOnlyForItsUser() {
        long mine = notify(recipient);

        assertThat(notifications.findByIdAndUserId(mine, recipient)).isPresent();
        assertThat(notifications.findByIdAndUserId(mine, other)).isEmpty();
    }

    @Test
    void readsTheNumbersAndTitlesOfTheChapters() {
        long another = insertChapter(4, "La rive");

        List<ChapterTitleProjection> titles = notifications.findChapterTitles(List.of(chapter, another));

        assertThat(titles)
                .extracting(
                        ChapterTitleProjection::getId,
                        ChapterTitleProjection::getChapterNumber,
                        ChapterTitleProjection::getTitle)
                .containsExactlyInAnyOrder(tuple(chapter, 3, "Le pont"), tuple(another, 4, "La rive"));
    }

    private long notify(long userId) {
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, 1L, actor, chapter, null, "hello");
        return entities.persistAndFlush(
                new NotificationEntity(NotificationType.COMMENT_REPLY, userId, novel, message)).getId();
    }

    private long react(long authorId) {
        MessagePostedEvent reactedTo =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, 1L, authorId, chapter, null, "hello");
        long group = entities.persistAndFlush(NotificationEntity.reaction(actor, novel, reactedTo)).getId();
        put(actor, "🔥");
        notifications.linkReactions(group, "CHAPTER_COMMENT", 1L, actor);

        return group;
    }

    private void put(long reactor, String emoji) {
        nativeQuery("""
                INSERT INTO comment_reaction (source_kind, source_id, user_id, emoji, created_at)
                VALUES ('CHAPTER_COMMENT', 1, :user, :emoji, now())
                """, Map.of("user", reactor, "emoji", emoji)).executeUpdate();
    }

    private void vote(long voter, int value) {
        nativeQuery("""
                INSERT INTO comment_vote (source_kind, source_id, user_id, value, created_at)
                VALUES ('CHAPTER_COMMENT', 1, :user, :value, now())
                """, Map.of("user", voter, "value", value)).executeUpdate();
    }

    private NotificationEntity found(long id) {
        return Objects.requireNonNull(entities.find(NotificationEntity.class, id));
    }

    /** Another connection runs outside the transaction of the test, as a concurrent writer would. */
    private boolean tryLockFromAnotherConnection(long userId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_xact_lock(?, ?)")) {
            statement.setInt(1, NotificationRepository.BELL_LOCK);
            statement.setInt(2, (int) userId);

            try (ResultSet result = statement.executeQuery()) {
                result.next();

                return result.getBoolean(1);
            }
        }
    }

    private long reader(String pseudo) {
        return insert("""
                INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                """, Map.of("pseudo", pseudo, "email", pseudo + "@example.com"));
    }

    private long insertNovel() {
        return insert("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES ('Novel', 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """, Map.of());
    }

    private long insertChapter(int number, String title) {
        return insert("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, :number, :title, now(), '/c/' || :number
                FROM novel_editions WHERE novel_id = :novelId RETURNING id
                """, Map.of("novelId", novel, "number", number, "title", title));
    }

    private long insert(String sql, Map<String, Object> parameters) {
        return ((Number) nativeQuery(sql, parameters).getSingleResult()).longValue();
    }

    private Query nativeQuery(String sql, Map<String, Object> parameters) {
        Query query = entities.getEntityManager().createNativeQuery(sql);
        parameters.forEach(query::setParameter);

        return query;
    }
}
