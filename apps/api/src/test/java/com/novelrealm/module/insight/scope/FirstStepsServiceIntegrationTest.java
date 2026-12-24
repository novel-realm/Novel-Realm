package com.novelrealm.module.insight.scope;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

/** The members of these tests are the team, which no other test fills. */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class FirstStepsServiceIntegrationTest {

    private static final InsightScopeRequest TEAM = new InsightScopeRequest(28, InsightGroupType.TEAM);

    @Autowired private JdbcClient jdbc;
    @Autowired private FirstStepsService firstSteps;

    private Rows rows;
    private long novel;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        novel = rows.novel("Lantern City", "chikari", 3);
    }

    @Test
    void eachStepCountsAmongTheMembersOfTheStepBefore() {
        rows.opens(newcomer("Collector"), novel);
        long glance = rows.opens(newcomer("Glance"), novel);
        rows.reads(glance, 2, 1_000);
        rows.reads(glance, 1, 1_000);
        rows.finishes(rows.opens(newcomer("OneDay"), novel), 1, 1);
        long regular = rows.opens(newcomer("Regular"), novel);
        rows.finishes(regular, 1, 2);
        rows.reads(regular, 1, 1_000);
        jdbc.sql("UPDATE member_novel SET favorite_at = NULL WHERE id = ?").param(regular).update();
        long keeper = rows.opens(newcomer("Keeper"), novel);
        rows.finishes(keeper, 1, 2);
        rows.finishes(keeper, 2, 1);

        assertThat(firstSteps.firstSteps(TEAM)).isEqualTo(new FirstStepsResponse(5, 4, 3, 2, 1));
    }

    @Test
    void whatAMemberReadBeforeJoiningIsNoStep() {
        long imported = rows.opens(newcomer("Imported"), novel);
        rows.finishes(imported, 1, 20);
        rows.finishes(imported, 2, 15);

        assertThat(firstSteps.firstSteps(TEAM)).isEqualTo(new FirstStepsResponse(1, 0, 0, 0, 0));
    }

    @Test
    void onlyTheMembersOfTheGroupWhoJoinedInThePeriodCount() {
        long before = rows.member("Before", 28);
        rows.joinsTeam(before);
        rows.reads(rows.opens(before, novel), 1, 1_000);
        rows.member("Outsider", 5);

        assertThat(firstSteps.firstSteps(TEAM)).isEqualTo(new FirstStepsResponse(0, 0, 0, 0, 0));
        assertThat(firstSteps.firstSteps(new InsightScopeRequest(90, InsightGroupType.TEAM)).joined()).isOne();
    }

    private long newcomer(String pseudo) {
        long member = rows.member(pseudo, 10);
        rows.joinsTeam(member);

        return member;
    }
}
