package com.novelrealm.module.review;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.supervision.SuspendedMemberGateTest.MemberApi;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@Transactional
class ReviewTakedownServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private ReviewTakedownService takedowns;

    private MemberApi api;
    private long author;
    private String reviews;
    private long review;

    @BeforeEach
    void writeAReview() throws Exception {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        author = rows.member("Author", 30);
        reviews = "/api/novels/" + rows.novel("Lantern City", "chikari", 1) + "/reviews";
        api.acceptTerms(author);
        review = write(2, "Its readers are idiots").get("id").asLong();
    }

    @Test
    void aHiddenReviewKeepsItsRatingAndGivesItsTextBackOnceRestored() throws Exception {
        var before = own();

        assertThat(takedowns.hide(review)).isTrue();

        assertThat(own().get("body").isNull()).isTrue();
        assertThat(own().get("rating").asInt()).isEqualTo(2);
        assertThat(takedowns.hide(review)).as("nothing left to hide").isFalse();

        takedowns.restore(review);

        assertThat(own()).isEqualTo(before);
    }

    @Test
    void aNewRatingLeavesTheHiddenTextHiddenEvenSentAgainByAnOldEditor() throws Exception {
        takedowns.hide(review);

        assertThat(write(3, null).get("body").isNull()).isTrue();
        assertThat(write(4, "Its readers are idiots").get("body").isNull()).isTrue();

        takedowns.restore(review);

        assertThat(own().get("body").asString()).isEqualTo("Its readers are idiots");
        assertThat(own().get("rating").asInt()).isEqualTo(4);
    }

    @Test
    void aReviewWrittenAgainReplacesTheHiddenText() throws Exception {
        takedowns.hide(review);
        write(2, "Not for me");

        takedowns.restore(review);

        assertThat(own().get("body").asString()).isEqualTo("Not for me");
        assertThat(takedowns.hide(review)).isTrue();
    }

    private JsonNode own() throws Exception {
        entities.clear();

        return api.get(author, reviews + "/me");
    }

    private JsonNode write(int rating, @Nullable String text) throws Exception {
        String body = text == null ? "null" : "\"" + text + "\"";
        var answer = api.call(author, "PUT", reviews, "{\"rating\": %d, \"body\": %s}".formatted(rating, body));
        assertThat(answer.status()).as(answer.body()).isEqualTo(200);

        return answer.json();
    }
}
