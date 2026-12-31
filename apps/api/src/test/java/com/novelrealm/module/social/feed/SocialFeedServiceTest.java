package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.PostgresFunctionCallsGateTest.FunctionCalls;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.platform.web.CursorPageResponse;

/**
 * The « Abonnements » page against a site full of posts by members the viewer does not follow: it holds the posts of
 * the members followed and the viewer's own, and tests who may read whom per member rather than per post of the site.
 */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
class SocialFeedServiceTest {

    private static final int STRANGERS = 40;
    private static final int POSTS_PER_STRANGER = 3;
    private static final int BOOKS = 6;
    private static final Instant START = Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(1, ChronoUnit.DAYS);

    @Autowired private SocialFeedService feed;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactions;
    @MockitoSpyBean private LocatorService locators;

    private final List<Long> users = new ArrayList<>();
    private final List<Long> novels = new ArrayList<>();
    private long viewer;
    private String viewerEmail;
    private long olderFollowed;
    private long own;
    private long newerFollowed;

    @BeforeEach
    void prepare() {
        viewer = member();
        long followed = member();
        long requested = member();
        viewerEmail = jdbc.sql("SELECT email FROM users WHERE id = ?").param(viewer).query(String.class).single();
        jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status) VALUES (?, ?, 'FOLLOWING'), (?, ?, 'REQUESTED')")
                .params(viewer, followed, viewer, requested).update();

        olderFollowed = post(followed, 1);
        own = post(viewer, 2);
        newerFollowed = post(followed, 3);
        long hidden = post(followed, 4);
        post(requested, 5);
        jdbc.sql("INSERT INTO social_hidden_post(owner_id, post_id) VALUES (?, ?)").params(viewer, hidden).update();

        for (int stranger = 0; stranger < STRANGERS; stranger++) {
            long author = member();

            for (int index = 0; index < POSTS_PER_STRANGER; index++) {
                post(author, 10 + stranger * POSTS_PER_STRANGER + index);
            }
        }
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
        Works.remove(jdbc, novels);
    }

    @Test
    void aPageOfPostsOnManyBooksLocatesThemInOneBatch() {
        for (int book = 0; book < BOOKS; book++) {
            long chapter = chapterOfANewBook(book);
            jdbc.sql("""
                    INSERT INTO social_post(author_id, kind, body, novel_id, chapter_id, published_at)
                    SELECT ?, 'NOTE', 'On a book', novel_id, id, now() FROM chapters WHERE id = ?
                    """).params(viewer, chapter).update();
        }

        CursorPageResponse<SocialPostResponse> page = feed.feed(viewerEmail, "following", null, 20);

        assertThat(page.items()).filteredOn(post -> post.book() != null).hasSize(BOOKS)
                .allSatisfy(post -> assertThat(Objects.requireNonNull(post.book()).chapterRef()).isNotNull());
        verify(locators, times(1)).locate(anyCollection(), any(), any());
    }

    @Test
    void theFollowingPagesHoldTheFollowedAndOwnPostsNewestFirstPastAPostTheViewerHid() {
        CursorPageResponse<SocialPostResponse> first = feed.feed(viewerEmail, "following", null, 2);
        CursorPageResponse<SocialPostResponse> second = feed.feed(viewerEmail, "following", first.nextCursor(), 2);

        assertThat(first.items()).extracting(SocialPostResponse::id).containsExactly(newerFollowed, own);
        assertThat(second.items()).extracting(SocialPostResponse::id).containsExactly(olderFollowed);
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void theFollowingPageTestsWhoMayReadWhomOncePerMemberRatherThanOncePerPostOfTheSite() {
        // The count holds for the plan the tables' statistics lead to: stale ones, left by an earlier test of the
        // shared database, could make the planner test every post, as the load test's site would not.
        jdbc.sql("ANALYZE users, social_follow, social_post, social_hidden_post").update();

        Long calls = transactions.execute(status -> {
            var checks = new FunctionCalls(jdbc, "social_can_read");
            feed.feed(viewerEmail, "following", null, 20);

            return checks.count();
        });

        assertThat(calls).isLessThanOrEqualTo(10L);
    }

    @Test
    void aLargeFollowingChecksVisibilityOnlyUntilThePageIsFull() {
        jdbc.sql("""
                INSERT INTO social_follow(follower_id, followed_id, status)
                SELECT :viewer, id, 'FOLLOWING' FROM users WHERE id IN (:authors)
                """).param("viewer", viewer).param("authors", users.subList(users.size() - STRANGERS, users.size())).update();
        jdbc.sql("ANALYZE users, social_follow, social_post, social_hidden_post").update();

        Long calls = transactions.execute(status -> {
            var checks = new FunctionCalls(jdbc, "social_post_listed");
            var page = feed.feed(viewerEmail, "following", null, 5);
            assertThat(page.items()).hasSize(5);

            return checks.count();
        });

        assertThat(calls).isLessThanOrEqualTo(6L);
    }

    private long member() {
        String email = "feed-" + UUID.randomUUID() + "@example.test";
        long id = jdbc.sql("""
                INSERT INTO users(pseudo, email, password, created_at, updated_at) VALUES (?, ?, 'x', now(), now()) RETURNING id
                """).params(email.substring(0, 20), email).query(Long.class).single();
        users.add(id);

        return id;
    }

    private long chapterOfANewBook(int book) {
        long novel = jdbc.sql("""
                INSERT INTO novels(title, author, created_at, updated_at)
                VALUES (?, 'Writer', now(), now()) RETURNING id
                """).param("Book " + book).query(Long.class).single();
        novels.add(novel);

        return jdbc.sql("""
                WITH edition AS (
                    INSERT INTO novel_editions (novel_id, source, address, language)
                    VALUES (?, 'legacy', 'feed-' || ?, 'en') RETURNING id, novel_id)
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, address, created_at)
                SELECT novel_id, id, 1, 'One', '/chapter/1', now() FROM edition RETURNING id
                """).params(novel, novel).query(Long.class).single();
    }

    private long post(long author, int minute) {
        return jdbc.sql("""
                INSERT INTO social_post(author_id, kind, body, published_at) VALUES (?, 'NOTE', 'A note', ?) RETURNING id
                """).params(author, Timestamp.from(START.plus(minute, ChronoUnit.MINUTES)))
                .query(Long.class).single();
    }
}
