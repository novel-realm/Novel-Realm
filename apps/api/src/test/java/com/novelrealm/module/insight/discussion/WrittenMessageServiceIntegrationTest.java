package com.novelrealm.module.insight.discussion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class WrittenMessageServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.ALL);

    @Autowired private JdbcClient jdbc;
    @Autowired private WrittenMessageService service;

    private Rows rows;
    private long novel;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        novel = rows.novel("Lantern City", "chikari", 5);
    }

    @Test
    void messagesOfTheSameInstantKeepTheirOrderFromPageToPage() {
        long member = rows.member("Writer", 60);
        long chapter = rows.chapter(novel, 3);
        long first = rows.comments(member, chapter, "One", 2);
        long second = rows.comments(member, chapter, "Two", 2);
        long third = rows.comments(member, chapter, "Three", 2);
        long latest = rows.comments(member, chapter, "Four", 1);

        WrittenMessagePageResponse start = service.messages(WEEK, member, 0, 2);
        WrittenMessagePageResponse rest = service.messages(WEEK, member, 1, 2);
        WrittenMessagePageResponse past = service.messages(WEEK, member, 9, 2);

        assertThat(start.messages()).extracting(WrittenMessageResponse::id).containsExactly(latest, third);
        assertThat(rest.messages()).extracting(WrittenMessageResponse::id).containsExactly(second, first);
        assertThat(past).isEqualTo(new WrittenMessagePageResponse(List.of(), 4));
    }

    @Test
    void aMemberIsShownWhateverThePeriodAndTheGroup() {
        long friend = rows.member("Friend", 60);
        rows.joinsTeam(friend);
        rows.comments(friend, rows.chapter(novel, 1), "Long ago", 50);
        var others = new InsightScopeRequest(7, InsightGroupType.MEMBERS);

        assertThat(service.messages(others, friend, 0, 15).total()).isEqualTo(1);
        assertThat(service.messages(WEEK, null, 0, 100).messages()).extracting(WrittenMessageResponse::memberId)
                .doesNotContain(friend);
    }

    @Test
    void theGroupKeepsTheMessagesOfTheTeamOrOfTheOthers() {
        long friend = rows.member("Friend", 60);
        long reader = rows.member("Reader", 60);
        rows.joinsTeam(friend);
        rows.comments(friend, rows.chapter(novel, 1), "Ours", 0);
        rows.comments(reader, rows.chapter(novel, 1), "Theirs", 0);

        assertThat(service.messages(new InsightScopeRequest(7, InsightGroupType.TEAM), null, 0, 100).messages())
                .extracting(WrittenMessageResponse::memberId).contains(friend).doesNotContain(reader);
        assertThat(service.messages(new InsightScopeRequest(7, InsightGroupType.MEMBERS), null, 0, 100).messages())
                .extracting(WrittenMessageResponse::memberId).contains(reader).doesNotContain(friend);
    }

    @Test
    void thePageOfAPrivateMemberNamesNoNovel() {
        long member = rows.member("Discreet", 60);
        rows.hidesProfile(member);
        rows.comments(member, rows.chapter(novel, 4), "What a twist", 0);

        WrittenMessageResponse own = service.messages(WEEK, member, 0, 15).messages().getFirst();
        WrittenMessageResponse among = service.messages(WEEK, null, 0, 100).messages().stream()
                .filter(message -> message.memberId() == member).findFirst().orElseThrow();

        assertThat(own.novelId()).isNull();
        assertThat(own.novelTitle()).isNull();
        assertThat(own.chapter()).isEqualTo(4);
        assertThat(among.novelId()).isEqualTo(novel);
        assertThat(among.novelTitle()).isEqualTo("Lantern City");
    }

    @Test
    void aHiddenReviewAndAWordlessPostAreListedAsTheyAre() {
        long member = rows.member("Critic", 60);
        jdbc.sql("""
                INSERT INTO review (user_id, novel_id, rating, hidden_body, hidden_at, created_at, updated_at)
                VALUES (?, ?, 2, 'Dull', now(), now() AT TIME ZONE 'UTC', now() AT TIME ZONE 'UTC')
                """).params(member, novel).update();
        jdbc.sql("INSERT INTO social_post (author_id, kind, published_at) VALUES (?, 'NOTE', now() - interval '1 day')")
                .param(member).update();

        List<WrittenMessageResponse> messages = service.messages(WEEK, member, 0, 15).messages();

        assertThat(messages).extracting(WrittenMessageResponse::kind)
                .containsExactly(WrittenMessageKind.REVIEW, WrittenMessageKind.POST);
        assertThat(messages.getFirst()).returns("Dull", WrittenMessageResponse::body)
                .returns(true, WrittenMessageResponse::hidden).returns(2, WrittenMessageResponse::rating);
        assertThat(messages.getLast().body()).isNull();
        assertThat(messages.getLast().novelTitle()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"0, 0, PAGE_SIZE_OUT_OF_RANGE", "0, 101, PAGE_SIZE_OUT_OF_RANGE", "-1, 15, INVALID_PARAMETER"})
    void aPageOutOfRangeIsRefused(int page, int size, Platform code) {
        assertThatThrownBy(() -> service.messages(WEEK, null, page, size)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code()).isEqualTo(code));
    }
}
