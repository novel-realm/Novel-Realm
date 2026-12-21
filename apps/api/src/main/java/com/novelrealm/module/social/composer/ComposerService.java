package com.novelrealm.module.social.composer;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.composer.ComposerContextResponse.SuggestedChapter;
import com.novelrealm.module.social.composer.ComposerContextResponse.SuggestedNovel;
import com.novelrealm.module.social.composer.ComposerContextResponse.SuggestedQuote;

@Service
@Transactional(readOnly = true)
class ComposerService {

    /** The status of a novel its site completed, as the app's sources write it (Mihon's {@code SManga.COMPLETED}). */
    static final int COMPLETED = 2;

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommunityPolicyService limits;
    private final LocatorService locators;

    ComposerService(JdbcClient jdbc, SocialAccessService access, CommunityPolicyService limits, LocatorService locators) {
        this.jdbc = jdbc;
        this.access = access;
        this.limits = limits;
        this.locators = locators;
    }

    ComposerContextResponse context(String email) {
        long viewer = access.viewer(email);
        SuggestedChapter chapter = chapter(viewer);
        SuggestedQuote quote = quote(viewer);
        SuggestedNovel finished = finished(viewer);
        List<Book> books = Stream.of(
                        chapter == null ? null : new Book(chapter.novelId(), chapter.chapterId()),
                        quote == null ? null : new Book(quote.novelId(), quote.chapterId()),
                        finished == null ? null : new Book(finished.novelId(), null))
                .filter(Objects::nonNull)
                .toList();
        LocatorProjection located = locators.locate(books, Book::novelId, Book::chapterId);

        return new ComposerContextResponse(limits.termsAccepted(viewer), limits.imagesAllowed(viewer),
                chapter == null ? null : chapter.located(located), quote == null ? null : quote.located(located),
                finished == null ? null : finished.located(located));
    }

    @Transactional
    void acceptTerms(String email) {
        long viewer = access.viewer(email);
        access.lockMembers(viewer, viewer);
        limits.accept(viewer);
    }

    /**
     * The chapter the member finished or read last within two days, among those their sync linked to the catalogue. A
     * suggestion that led to a post in the last week is not offered again.
     */
    private @Nullable SuggestedChapter chapter(long viewer) {
        return jdbc.sql("""
                SELECT n.id AS novel_id, n.title AS novel_title, n.cover_image_url, c.id AS chapter_id, c.chapter_number,
                    NULL AS novel_ref, NULL AS chapter_ref
                FROM member_chapter mc JOIN chapters c ON c.id = mc.chapter_id JOIN novels n ON n.id = c.novel_id
                WHERE mc.user_id = ? AND mc.read
                  AND (mc.finished_at > now() - interval '48 hours' OR mc.last_read_at > now() - interval '48 hours')
                  AND NOT EXISTS (SELECT 1 FROM social_post p WHERE p.author_id = mc.user_id AND p.chapter_id = c.id
                      AND p.published_at > now() - interval '7 days')
                ORDER BY greatest(mc.finished_at, mc.last_read_at) DESC, mc.id DESC LIMIT 1
                """).param(viewer).query(SuggestedChapter.class).optional().orElse(null);
    }

    private @Nullable SuggestedQuote quote(long viewer) {
        return jdbc.sql("""
                SELECT q.id AS quote_id, n.id AS novel_id, n.title AS novel_title, n.cover_image_url, c.id AS chapter_id,
                    c.chapter_number, c.title AS chapter_title, q.quoted_text, NULL AS novel_ref, NULL AS chapter_ref
                FROM passage_annotation q JOIN chapters c ON c.id = q.chapter_id JOIN novels n ON n.id = c.novel_id
                WHERE q.user_id = ? AND q.kind = 'QUOTE' AND q.quoted_text IS NOT NULL
                  AND q.created_at > now() - interval '7 days'
                  AND NOT EXISTS (SELECT 1 FROM social_post p WHERE p.quote_id = q.id)
                ORDER BY q.created_at DESC, q.id DESC LIMIT 1
                """).param(viewer).query(SuggestedQuote.class).optional().orElse(null);
    }

    /**
     * A novel its site says is completed, in the status the member's snapshot carries, whose last chapter the member
     * read this week: the last chapter of the edition they read it in.
     */
    private @Nullable SuggestedNovel finished(long viewer) {
        return jdbc.sql("""
                SELECT n.id AS novel_id, n.title AS novel_title, n.cover_image_url, NULL AS novel_ref
                FROM member_novel mn
                JOIN novel_editions e ON e.id = mn.edition_id JOIN novels n ON n.id = e.novel_id
                JOIN chapters last ON last.edition_id = e.id
                    AND last.chapter_number = (SELECT max(chapter_number) FROM chapters WHERE edition_id = e.id)
                JOIN member_chapter mc ON mc.member_novel_id = mn.id AND mc.chapter_id = last.id AND mc.read
                WHERE mn.user_id = ? AND mn.status = ?
                  AND greatest(mc.finished_at, mc.last_read_at) > now() - interval '7 days'
                  AND NOT EXISTS (SELECT 1 FROM social_post p WHERE p.author_id = mn.user_id AND p.novel_id = n.id
                      AND p.published_at > now() - interval '7 days')
                ORDER BY greatest(mc.finished_at, mc.last_read_at) DESC LIMIT 1
                """).params(viewer, COMPLETED).query(SuggestedNovel.class).optional().orElse(null);
    }

    private record Book(long novelId, @Nullable Long chapterId) {}
}
