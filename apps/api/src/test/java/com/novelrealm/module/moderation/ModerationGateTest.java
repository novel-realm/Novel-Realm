package com.novelrealm.module.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.discussion.takedown.ChapterCommentTakedownService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.messaging.takedown.DirectMessageTakedownService;
import com.novelrealm.module.passage.takedown.PassageCommentTakedownService;
import com.novelrealm.module.review.ReviewTakedownService;
import com.novelrealm.module.social.takedown.PostTakedownService;
import com.novelrealm.module.social.takedown.ReplyTakedownService;

/** The way of a report through the routes of the team. {@link CaseRows} writes what the tests of the moderation read. */
@ModerationGateTest.OnTheDatabase
public class ModerationGateTest {

    private static final String CASES = "/api/admin/moderation/cases";
    private static final String ACTIONS = "/api/admin/moderation/actions";

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private MockMvcTester mvc;
    @Autowired private ChapterCommentTakedownService chapterComments;

    private Rows rows;
    private CaseRows cases;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        cases = new CaseRows(jdbc, reports);
        cases.administrator();
    }

    @Test
    void aDecidedCaseLeavesTheQueueAndComesBackWhenTheDecisionIsUndone() {
        long author = rows.member("Noctis", 20);
        long comment = rows.comments(author, rows.chapter(rows.novel("Lantern City", "chikari", 3), 2), "She dies.", 0);
        long report = cases.report(rows.member("Moonquill", 20), author, CommunityReportService.Target.CHAPTER_COMMENT, comment, "SPAM");
        when(chapterComments.hide(comment)).thenReturn(true);

        assertThat(mvc.post().uri(CASES + "/{id}/decision", report).with(csrf()).with(user(CaseRows.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"move\":\"HIDE\",\"reason\":\"SPAM\"}"))
                .hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                        {"kind": "HID_MESSAGE", "pseudo": "Noctis", "reason": "SPAM", "admin": "Kaelis", "undoable": true}
                        """);
        assertThat(mvc.get().uri(CASES).with(user(CaseRows.ADMIN))).bodyJson().extractingPath("$.items").asArray().isEmpty();

        long action = jdbc.sql("SELECT max(id) FROM moderation_action").query(Long.class).single();
        assertThat(mvc.post().uri(ACTIONS + "/{id}/undo", action).with(csrf()).with(user(CaseRows.ADMIN)))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(chapterComments).restore(comment);
        assertThat(mvc.get().uri(CASES).with(user(CaseRows.ADMIN))).bodyJson().extractingPath("$.items[0].id").asNumber()
                .isEqualTo((int) report);
    }

    /** The whole application on the database, but for the services of the modules that own the messages and the accounts. */
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @SpringBootTest
    @AutoConfigureMockMvc
    @Import(PostgresContainerConfiguration.class)
    @TestPropertySource(properties = "app.admin-emails=" + CaseRows.ADMIN)
    @Transactional
    @MockitoBean(types = {MemberSupervisionService.class, MemberSuspensionService.class, ChapterCommentTakedownService.class,
        PassageCommentTakedownService.class, ReviewTakedownService.class, PostTakedownService.class, ReplyTakedownService.class,
        DirectMessageTakedownService.class})
    public @interface OnTheDatabase {}

    /** Reports go through the service readers use, which keeps the evidence of what they saw. */
    public record CaseRows(JdbcClient jdbc, CommunityReportService reports) {

        public static final String ADMIN = "kaelis@example.test";

        public long administrator() {
            return jdbc.sql("""
                    INSERT INTO users(pseudo, email, password, created_at, updated_at)
                    VALUES ('Kaelis', ?, 'x', now() AT TIME ZONE 'UTC', now() AT TIME ZONE 'UTC') RETURNING id
                    """).param(ADMIN).query(Long.class).single();
        }

        public long report(long reader, long author, CommunityReportService.Target kind, long target, @Nullable String reason) {
            return report(reader, author, kind, target, null, reason);
        }

        /** {@code parent} is the post of a reply, or the conversation of a message. */
        public long report(long reader, long author, CommunityReportService.Target kind, long target, @Nullable Long parent,
                @Nullable String reason) {
            reports.submit(reader, author, kind, target, parent, reason, reason == null ? "In my own words" : null);

            return jdbc.sql("SELECT max(id) FROM social_report WHERE reporter_id = ?").param(reader).query(Long.class).single();
        }

        public long answers(long member, long comment, String body) {
            return jdbc.sql("""
                    INSERT INTO chapter_comment(chapter_id, user_id, parent_id, body, created_at, updated_at)
                    SELECT chapter_id, ?, id, ?, now() AT TIME ZONE 'UTC', now() AT TIME ZONE 'UTC'
                    FROM chapter_comment WHERE id = ? RETURNING id
                    """).params(member, body, comment).query(Long.class).single();
        }

        public long posts(long member, @Nullable Long novel, String body) {
            return jdbc.sql("INSERT INTO social_post(author_id, kind, novel_id, body) VALUES (?, 'NOTE', ?, ?) RETURNING id")
                    .param(member).param(novel).param(body).query(Long.class).single();
        }

        public long replies(long member, long post, String body) {
            return jdbc.sql("INSERT INTO social_reply(post_id, author_id, body, legacy_private) VALUES (?, ?, ?, false) RETURNING id")
                    .params(post, member, body).query(Long.class).single();
        }

        public long conversation(long one, long other) {
            long conversation = jdbc.sql("INSERT INTO dm_conversation(direct_low, direct_high) VALUES (?, ?) RETURNING id")
                    .params(Math.min(one, other), Math.max(one, other)).query(Long.class).single();
            jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                    .params(conversation, one, conversation, other).update();

            return conversation;
        }

        public long writes(long member, long conversation, String body) {
            return jdbc.sql("""
                    INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body)
                    VALUES (?, ?, gen_random_uuid(), repeat('a', 64), 'TEXT', ?) RETURNING id
                    """).params(conversation, member, body).query(Long.class).single();
        }

        public long suspension(long member) {
            return jdbc.sql("""
                    INSERT INTO member_suspension(user_id, reason_code, ends_at) VALUES (?, 'SPAM', now() + interval '7 days')
                    RETURNING id
                    """).param(member).query(Long.class).single();
        }
    }
}
