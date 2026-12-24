package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;

@ModerationGateTest.OnTheDatabase
class FormerStateJobIntegrationTest {

    private static final FormerStateProjection RENAMING = FormerStateProjection.NOTHING.renaming("hunter2", "Noctis");

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private ModerationLogService log;
    @Autowired private FormerStateJob job;
    @Autowired private MemberSupervisionService members;

    private long admin;
    private long member;

    @BeforeEach
    void prepare() {
        admin = new CaseRows(jdbc, reports).administrator();
        member = new Rows(jdbc).member("Noctis", 50);
    }

    @Test
    void aProfileClearedMoreThanThirtyDaysAgoIsForgottenOnceEvenWhenItsClearingWasUndone() {
        var old = new ClearedProfileProjection("Old", "/uploads/old.jpg", null);
        var givenBack = new ClearedProfileProjection("Undone", "/uploads/undone.jpg", null);
        long due = clear(old, 31);
        long recent = clear(new ClearedProfileProjection("Recent", null, null), 29);
        long undone = undone(clear(givenBack, 40));

        job.forget();
        job.forget();

        verify(members).forgetProfile(old);
        verify(members).forgetProfile(givenBack);
        verify(members, times(2)).forgetProfile(any());
        assertThat(stored(undone)).doesNotContain("Undone");
        assertUndoable(due, false);
        assertUndoable(recent, true);
    }

    @Test
    void aFormerPseudoIsForgottenAfterSevenDaysEvenWhenTheRenameWasUndone() {
        long due = act(ModerationActionKind.RENAMED, "Noctis", RENAMING, 8);
        long recent = act(ModerationActionKind.RENAMED, "Noctis", RENAMING, 6);
        long undone = undone(act(ModerationActionKind.RENAMED, "Noctis", RENAMING, 8));

        job.forget();

        assertThat(stored(due)).doesNotContain("hunter2").contains("Noctis");
        assertThat(stored(undone)).doesNotContain("hunter2");
        assertThat(stored(recent)).contains("hunter2");
        assertUndoable(due, false);
        assertUndoable(recent, true);
    }

    private void assertUndoable(long action, boolean undoable) {
        assertThat(log.line(action)).hasValueSatisfying(line -> assertThat(line.undoable()).isEqualTo(undoable));
    }

    private String stored(long action) {
        return jdbc.sql("SELECT to_jsonb(a)::text FROM moderation_action a WHERE id = ?").param(action).query(String.class).single();
    }

    private long undone(long action) {
        jdbc.sql("UPDATE moderation_action SET undone_at = now() WHERE id = ?").param(action).update();

        return action;
    }

    private long clear(ClearedProfileProjection profile, int daysAgo) {
        return act(ModerationActionKind.CLEARED_PROFILE, null, FormerStateProjection.NOTHING.clearing(profile), daysAgo);
    }

    private long act(ModerationActionKind kind, @Nullable String detail, FormerStateProjection before, int daysAgo) {
        long action = log.write(new DoneActionProjection(kind, member, admin, null, null, detail, null, null, before)).id();
        jdbc.sql("UPDATE moderation_action SET done_at = now() - make_interval(days => ?) WHERE id = ?")
                .params(daysAgo, action).update();

        return action;
    }
}
