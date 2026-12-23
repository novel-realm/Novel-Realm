package com.novelrealm.module.discussion.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository.ChapterCommentCount;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class ChapterCommentRepositoryTest {

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 10);
    private static final Collection<Long> NOBODY = HiddenMembersProjection.none().asParameter();

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private ChapterCommentRepository comments;

    private long reader;
    private long chapter;
    private long otherChapter;
    private long novel;

    @BeforeEach
    void seed() {
        reader = user();
        novel = novel();
        chapter = chapter(novel, 1);
        otherChapter = chapter(novel, 2);
    }

    @Test
    void listsTheThreadsNewestFirstKeepingADeletedRootOnlyWhileItHasLiveReplies() {
        ChapterCommentEntity oldest = comment(chapter, null, "2026-12-01T00:00:00Z");
        ChapterCommentEntity tombstone = deleted(comment(chapter, null, "2026-12-01T01:00:00Z"));
        comment(chapter, tombstone, "2026-12-01T02:00:00Z");
        deleted(comment(chapter, null, "2026-12-01T03:00:00Z"));
        comment(otherChapter, null, "2026-12-01T04:00:00Z");

        Page<ChapterCommentEntity> roots = comments.findRootsRecent(chapter, NOBODY, NOBODY, FIRST_PAGE);

        assertThat(roots.getContent()).extracting(ChapterCommentEntity::getId)
                .containsExactly(tombstone.getId(), oldest.getId());
        assertThat(roots.getTotalElements()).isEqualTo(2);
    }

    @Test
    void listsTheThreadsWithTheMostLiveRepliesFirst() {
        ChapterCommentEntity quiet = comment(chapter, null, "2026-12-01T05:00:00Z");
        ChapterCommentEntity busy = comment(chapter, null, "2026-12-01T00:00:00Z");
        comment(chapter, busy, "2026-12-01T01:00:00Z");
        comment(chapter, busy, "2026-12-01T02:00:00Z");
        deleted(comment(chapter, quiet, "2026-12-01T06:00:00Z"));

        Page<ChapterCommentEntity> roots = comments.findRootsDiscussed(chapter, NOBODY, NOBODY, FIRST_PAGE);

        assertThat(roots.getContent()).extracting(ChapterCommentEntity::getId)
                .containsExactly(busy.getId(), quiet.getId());
    }

    @Test
    void loadsTheLiveRepliesOfSeveralThreadsOldestFirst() {
        ChapterCommentEntity first = comment(chapter, null, "2026-12-01T00:00:00Z");
        ChapterCommentEntity second = comment(chapter, null, "2026-12-01T00:00:01Z");
        ChapterCommentEntity late = comment(chapter, first, "2026-12-01T03:00:00Z");
        ChapterCommentEntity early = comment(chapter, second, "2026-12-01T02:00:00Z");
        deleted(comment(chapter, first, "2026-12-01T04:00:00Z"));

        List<ChapterCommentEntity> replies = comments.findRepliesOf(List.of(first.getId(), second.getId()));

        assertThat(replies).extracting(ChapterCommentEntity::getId).containsExactly(early.getId(), late.getId());
    }

    @Test
    void leavesOutTheThreadOfAHiddenAuthorAndATombstoneWhoseLiveRepliesAreAllHidden() {
        long hidden = user("hidden");
        ChapterCommentEntity seen = comment(chapter, null, "2026-12-01T00:00:00Z");
        comment(hidden, chapter, seen, "2026-12-01T00:30:00Z");
        ChapterCommentEntity hiddenRoot = comment(hidden, chapter, null, "2026-12-01T01:00:00Z");
        comment(chapter, hiddenRoot, "2026-12-01T01:30:00Z");
        ChapterCommentEntity tombstone = deleted(comment(chapter, null, "2026-12-01T02:00:00Z"));
        comment(hidden, chapter, tombstone, "2026-12-01T02:30:00Z");
        ChapterCommentEntity quiet = comment(chapter, null, "2026-12-01T03:00:00Z");

        Page<ChapterCommentEntity> recent = comments.findRootsRecent(chapter, List.of(hidden), NOBODY, FIRST_PAGE);
        Page<ChapterCommentEntity> discussed = comments.findRootsDiscussed(chapter, List.of(hidden), NOBODY, FIRST_PAGE);
        List<ChapterCommentEntity> replies = comments.findVisibleRepliesOf(List.of(seen.getId()), List.of(hidden), NOBODY);
        List<ChapterCommentCount> counts = comments.countByChapters(List.of(chapter), List.of(hidden), NOBODY);

        assertThat(recent.getContent()).extracting(ChapterCommentEntity::getId)
                .containsExactly(quiet.getId(), seen.getId());
        assertThat(recent.getTotalElements()).isEqualTo(2);
        assertThat(discussed.getContent()).extracting(ChapterCommentEntity::getId)
                .containsExactly(quiet.getId(), seen.getId());
        assertThat(replies).isEmpty();
        assertThat(counts).extracting(ChapterCommentCount::getCount).containsExactly(2L);
    }

    @Test
    void aDeletedRootDisappearsAfterItsLastLiveReply() {
        ChapterCommentEntity root = comment(chapter, null, "2026-12-01T00:00:00Z");
        ChapterCommentEntity reply = comment(user("other"), chapter, root, "2026-12-01T01:00:00Z");
        deleted(comment(chapter, root, "2026-12-01T02:00:00Z"));
        deleted(root);
        entities.clear();

        assertThat(comments.findRootsRecent(chapter, NOBODY, NOBODY, FIRST_PAGE).getContent())
                .extracting(ChapterCommentEntity::getId).containsExactly(root.getId());
        assertThat(comments.findVisibleRepliesOf(List.of(root.getId()), NOBODY, NOBODY))
                .extracting(ChapterCommentEntity::getId).containsExactly(reply.getId());
        assertThat(comments.countByChapters(List.of(chapter), NOBODY, NOBODY))
                .extracting(ChapterCommentCount::getCount).containsExactly(1L);

        comments.findForInteractionById(reply.getId()).orElseThrow().softDelete();
        entities.flush();
        entities.clear();

        assertThat(comments.findRootsRecent(chapter, NOBODY, NOBODY, FIRST_PAGE)).isEmpty();
        assertThat(comments.countByChapters(List.of(chapter), NOBODY, NOBODY)).isEmpty();
    }

    @Test
    void countsTheLiveMessagesOfEachChapter() {
        ChapterCommentEntity root = comment(chapter, null, "2026-12-01T00:00:00Z");
        comment(chapter, root, "2026-12-01T01:00:00Z");
        deleted(comment(chapter, null, "2026-12-01T02:00:00Z"));
        comment(otherChapter, null, "2026-12-01T03:00:00Z");

        List<ChapterCommentCount> counts = comments.countByChapters(List.of(chapter, otherChapter), NOBODY, NOBODY);

        assertThat(counts).extracting(ChapterCommentCount::getChapterId, ChapterCommentCount::getCount)
                .containsExactlyInAnyOrder(tuple(chapter, 2L), tuple(otherChapter, 1L));
    }

    @Test
    void countsTheMessagesOfEveryChapterOfANovelByItsNovelAsByItsChapters() {
        long hidden = user("hidden");
        ChapterCommentEntity root = comment(chapter, null, "2026-12-01T00:00:00Z");
        comment(chapter, root, "2026-12-01T01:00:00Z");
        deleted(comment(chapter, null, "2026-12-01T02:00:00Z"));
        ChapterCommentEntity hiddenRoot = comment(hidden, otherChapter, null, "2026-12-01T03:00:00Z");
        comment(otherChapter, hiddenRoot, "2026-12-01T04:00:00Z");
        comment(otherChapter, null, "2026-12-01T05:00:00Z");
        comment(chapter(insert("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES ('Other', 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'other-novel', 'en' FROM novel RETURNING novel_id
                """), 1), null, "2026-12-01T06:00:00Z");

        List<ChapterCommentCount> byNovel = comments.countByNovel(novel, List.of(hidden), NOBODY);
        List<ChapterCommentCount> byChapters = comments.countByChapters(List.of(chapter, otherChapter), List.of(hidden), NOBODY);

        assertThat(byNovel).extracting(ChapterCommentCount::getChapterId, ChapterCommentCount::getCount)
                .containsExactlyInAnyOrder(tuple(chapter, 2L), tuple(otherChapter, 1L))
                .containsExactlyInAnyOrderElementsOf(byChapters.stream()
                        .map(count -> tuple(count.getChapterId(), count.getCount())).toList());
    }

    @Test
    void listsTheAuthorsOfTheLiveMessagesOfAChapterTheLatestToHaveWrittenFirst() {
        long early = user("early");
        long late = user("late");
        long gone = user("gone");
        ChapterCommentEntity root = comment(early, chapter, null, "2026-12-01T00:00:00Z");
        comment(late, chapter, root, "2026-12-01T01:00:00Z");
        comment(early, chapter, root, "2026-12-01T02:00:00Z");
        deleted(comment(gone, chapter, null, "2026-12-01T03:00:00Z"));
        comment(gone, otherChapter, null, "2026-12-01T04:00:00Z");

        List<Long> commenters = comments.findCommenterIds(chapter, FIRST_PAGE);

        assertThat(commenters).containsExactly(early, late);
    }

    private ChapterCommentEntity comment(long chapterId, @Nullable ChapterCommentEntity parent, String createdAt) {
        return comment(reader, chapterId, parent, createdAt);
    }

    private ChapterCommentEntity comment(
            long userId, long chapterId, @Nullable ChapterCommentEntity parent, String createdAt) {
        ChapterCommentEntity comment =
                entities.persistAndFlush(new ChapterCommentEntity(chapterId, userId, parent, "Text"));
        entities.getEntityManager()
                .createNativeQuery("UPDATE chapter_comment SET created_at = :createdAt WHERE id = :id")
                .setParameter("createdAt", Instant.parse(createdAt))
                .setParameter("id", comment.getId())
                .executeUpdate();
        return comment;
    }

    private ChapterCommentEntity deleted(ChapterCommentEntity comment) {
        comment.softDelete();

        return entities.persistAndFlush(comment);
    }

    private long user() {
        return user("reader");
    }

    private long user(String pseudo) {
        return ((Number) entities.getEntityManager().createNativeQuery("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :pseudo || '@example.com', 'LOCAL', now(), now()) RETURNING id
                        """)
                .setParameter("pseudo", pseudo)
                .getSingleResult()).longValue();
    }

    private long novel() {
        return insert("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES ('Title', 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel', 'en' FROM novel RETURNING novel_id
                """);
    }

    private long chapter(long novelId, int number) {
        return ((Number) entities.getEntityManager().createNativeQuery("""
                        INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                        SELECT novel_id, id, :number, 'Chapter', now(), '/c/' || :number
                        FROM novel_editions WHERE novel_id = :novelId RETURNING id
                        """)
                .setParameter("novelId", novelId)
                .setParameter("number", number)
                .getSingleResult()).longValue();
    }

    private long insert(String sql) {
        return ((Number) entities.getEntityManager().createNativeQuery(sql).getSingleResult()).longValue();
    }
}
