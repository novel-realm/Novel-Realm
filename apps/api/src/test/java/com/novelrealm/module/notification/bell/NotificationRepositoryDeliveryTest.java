package com.novelrealm.module.notification.bell;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class NotificationRepositoryDeliveryTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private NotificationRepository notices;

    @Test
    void onlyTheQueuedRecipientAndSequenceOfEachNoticeCanRing() {
        var members = new MemberRows(jdbc);
        long author = members.member("Writer");
        long first = members.member("First");
        long second = members.member("Second");
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Hello') RETURNING id")
                .param(author).query(Long.class).single();
        var rows = jdbc.sql("""
                INSERT INTO social_notice(user_id, actor_id, post_id, kind)
                VALUES (?, ?, ?, 'POST_MENTION'), (?, ?, ?, 'POST_MENTION') RETURNING id, user_id, seq
                """).params(first, author, post, second, author, post).query(Receipt.class).list();
        var one = rows.getFirst();
        var two = rows.getLast();
        Long[] ids = {one.id(), two.id()};
        Long[] recipients = {one.userId(), two.userId()};
        Long[] sequences = {one.seq(), two.seq()};

        assertThat(notices.findEligibleSocialSequences(ids, recipients, sequences)).containsExactlyInAnyOrder(one.seq(), two.seq());
        assertThat(notices.findEligibleSocialSequences(ids, new Long[] {two.userId(), one.userId()}, sequences)).isEmpty();
        assertThat(notices.findEligibleSocialSequences(ids, recipients, new Long[] {two.seq(), one.seq()})).isEmpty();
    }

    private record Receipt(long id, long userId, long seq) {}
}
