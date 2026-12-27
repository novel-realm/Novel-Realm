package com.novelrealm.module.messaging.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.PostgresFunctionCallsGateTest.FunctionCalls;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessagingCandidateServiceIntegrationTest {

    private static final String CANDIDATES = "/api/messaging/candidates";
    private static final String SETTINGS = "/api/messaging/settings";

    @LocalServerPort private int port;
    @Autowired private MessagingCandidateService candidates;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;

    @BeforeEach
    void prepare() {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void reachFollowsTheAudienceEachMemberChose() throws Exception {
        Member open = api.member("Open");
        api.follow(open, alice);
        Member stranger = api.member("Stranger");
        Member picky = api.member("Picky");
        api.call(picky, "PATCH", SETTINGS, Map.of("whoCanWrite", "FOLLOWING"), 200);
        Member closed = api.member("Closed");
        api.call(closed, "PATCH", SETTINGS, Map.of("whoCanWrite", "NOBODY"), 200);
        Member hidden = api.member("Hidden");
        api.call(hidden, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);

        assertThat(candidate(open).get("reach").asString()).isEqualTo("OPEN");
        assertThat(candidate(open).get("followsYou").asBoolean()).isTrue();
        assertThat(candidate(stranger).get("reach").asString()).isEqualTo("REQUEST");
        assertThat(candidate(picky).get("reach").asString()).isEqualTo("CLOSED");
        assertThat(candidate(closed).get("reach").asString()).isEqualTo("CLOSED");
        assertThat(candidate(hidden).get("reach").asString()).isEqualTo("CLOSED");
    }

    @Test
    void aPrivateMemberFollowedBackIsReachedOnlyThroughTheirRequests() throws Exception {
        Member hidden = api.member("Hidden");
        api.call(hidden, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);
        api.follow(alice, hidden);
        api.call(hidden, "PUT", "/api/me/follow-requests/" + alice.id() + "/accept", null, 204);

        var reached = candidate(hidden);

        assertThat(reached.get("following").asBoolean()).isTrue();
        assertThat(reached.get("reach").asString()).isEqualTo("REQUEST");
    }

    @Test
    void aRequestStaysPendingOnBothSidesUntilItIsAccepted() throws Exception {
        Member stranger = api.member("Stranger");
        long chat = api.open(alice, stranger);
        String thread = MessagingApiClient.CHATS + "/" + chat;
        api.send(alice, chat, "Hello");

        assertThat(candidate(stranger).get("reach").asString()).isEqualTo("PENDING");
        assertThat(reach(stranger, alice)).isEqualTo("PENDING");

        api.call(stranger, "PUT", thread + "/accept", null, 204);

        assertThat(candidate(stranger).get("reach").asString()).isEqualTo("OPEN");
        assertThat(reach(stranger, alice)).isEqualTo("OPEN");
    }

    @Test
    void aDeclinedRequestLooksPendingToItsSender() throws Exception {
        Member stranger = api.member("Stranger");
        long chat = api.open(alice, stranger);
        api.send(alice, chat, "Hello");

        api.call(stranger, "DELETE", MessagingApiClient.CHATS + "/" + chat + "/request", null, 204);

        assertThat(candidate(stranger).get("reach").asString()).isEqualTo("PENDING");
        assertThat(reach(stranger, alice)).isEqualTo("PENDING");
    }

    @Test
    void aMemberWhoAcceptsNobodyIsClosedBeforeTheirRequestIsPending() throws Exception {
        Member stranger = api.member("Stranger");
        api.send(alice, api.open(alice, stranger), "Hello");
        api.call(stranger, "PATCH", SETTINGS, Map.of("whoCanWrite", "NOBODY"), 200);

        assertThat(candidate(stranger).get("reach").asString()).isEqualTo("CLOSED");
    }

    @Test
    void blockedMembersAreNeverCandidates() throws Exception {
        Member blocked = api.member("Blocked");
        api.follow(alice, blocked);
        api.call(blocked, "PUT", "/api/me/blocks/" + alice.id(), null, 204);

        api.call(alice, "GET", CANDIDATES + "/" + blocked.id(), null, 404);
        assertThat(api.get(alice, CANDIDATES).get("items").size()).isZero();
        assertThat(api.get(alice, CANDIDATES + "?q=" + blocked.name()).get("items").size()).isZero();
        api.call(alice, "GET", CANDIDATES + "/" + alice.id(), null, 404);
    }

    @Test
    void anExistingConversationIsNamed() throws Exception {
        Member bob = api.member("Bob");
        long chat = api.open(alice, bob);

        assertThat(candidate(bob).get("conversationId").asLong()).isEqualTo(chat);
    }

    @Test
    void searchPutsFollowedMembersFirstThenPrefixMatches() throws Exception {
        String tag = Long.toString(System.nanoTime(), 36);
        Member inner = named("Zz" + tag);
        Member prefix = named(tag + "Bb");
        Member followed = named("Yy" + tag);
        api.follow(alice, followed);

        var items = api.get(alice, CANDIDATES + "?q=" + tag).get("items");

        assertThat(items.size()).isEqualTo(3);
        assertThat(items.get(0).at("/member/id").asLong()).isEqualTo(followed.id());
        assertThat(items.get(1).at("/member/id").asLong()).isEqualTo(prefix.id());
        assertThat(items.get(2).at("/member/id").asLong()).isEqualTo(inner.id());
        assertThat(api.get(alice, CANDIDATES).at("/items/0/member/id").asLong()).isEqualTo(followed.id());
    }

    @Test
    void memberAndConversationSearchesFoldAccentsButKeepPunctuationLiteral() throws Exception {
        String tag = Long.toString(System.nanoTime(), 36);
        Member expected = named("Écho_%" + tag);
        named("EchoXmore" + tag);
        String query = "?q=ECHO_%25" + tag;
        long chat = api.open(alice, expected);
        api.send(alice, chat, "Hello");

        JsonNode recipients = api.get(alice, CANDIDATES + query).get("items");
        JsonNode members = api.get(alice, "/api/members/search" + query).get("items");
        JsonNode conversations = api.get(alice, MessagingApiClient.CHATS + query).get("items");

        assertThat(recipients.size()).isOne();
        assertThat(members.size()).isOne();
        assertThat(recipients.at("/0/member/id").asLong()).isEqualTo(expected.id());
        assertThat(members.at("/0/id").asLong()).isEqualTo(expected.id());
        assertThat(conversations.size()).isOne();
        assertThat(conversations.at("/0/id").asLong()).isEqualTo(chat);
    }

    @Test
    void aSearchGoesOnPastItsFirstPage() throws Exception {
        String tag = Long.toString(System.nanoTime(), 36);
        Member first = named("A" + tag);
        Member second = named("B" + tag);
        Member third = named("C" + tag);
        String query = CANDIDATES + "?limit=2&q=" + tag;

        JsonNode page = api.get(alice, query);
        JsonNode rest = api.get(alice, query + "&cursor=" + page.get("nextCursor").asString());

        assertThat(page.get("items")).extracting(row -> row.at("/member/id").asLong())
                .containsExactly(first.id(), second.id());
        assertThat(rest.get("items")).extracting(row -> row.at("/member/id").asLong()).containsExactly(third.id());
        assertThat(rest.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void oneMemberComesWithTheNovelsBothReadersShareOnlyWhileTheirProfileIsReadable() throws Exception {
        long first = novel("First");
        long second = novel("Second");
        long theirsOnly = novel("Theirs");
        MemberRows rows = new MemberRows(jdbc);
        rows.library(alice.id(), rows.edition(first));
        rows.library(alice.id(), rows.edition(second));
        rows.read(alice.id(), firstChapter(first));
        Member reader = api.member("Reader");
        showcase(reader, first, second, theirsOnly);
        Member hidden = api.member("Hidden");
        showcase(hidden, first);
        api.call(hidden, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);

        try {
            var common = candidate(reader).get("commonNovels");

            assertThat(common.get("count").asLong()).isEqualTo(2);
            assertThat(common.at("/novels/0/id").asLong()).isEqualTo(first);
            assertThat(common.at("/novels/1/title").asString()).isEqualTo("Second");
            assertThat(common.at("/novels/0/novelRef/novelId").asLong()).isEqualTo(first);
            assertThat(common.at("/novels/1/novelRef/address").asString()).isEqualTo("novel-" + second);
            assertThat(candidate(hidden).at("/commonNovels/count").asLong()).isZero();
            assertThat(api.get(alice, CANDIDATES + "?q=" + reader.name()).at("/items/0/commonNovels").isNull()).isTrue();
        } finally {
            api.clean();
            Works.remove(jdbc, List.of(first, second, theirsOnly));
        }
    }

    @Test
    @Transactional
    void deepSearchChecksTheAudienceOnlyForThePageOfRecipients() {
        jdbc.sql("""
                INSERT INTO users(pseudo, email, created_at, updated_at)
                SELECT 'Pick' || i, 'pick' || i || '@example.test', now(), now() FROM generate_series(100, 199) i
                """).update();
        var checks = new FunctionCalls(jdbc, "social_in_audience");

        var page = candidates.list(alice.id(), "Pick", "90", 2);

        assertThat(page.items()).hasSize(2);
        assertThat(checks.count()).isLessThanOrEqualTo(6L);
    }

    private String reach(Member viewer, Member member) throws Exception {
        return api.get(viewer, CANDIDATES + "/" + member.id()).get("reach").asString();
    }

    private void showcase(Member member, long... novels) {
        for (long novel : novels) {
            jdbc.sql("INSERT INTO social_showcase(user_id, position, novel_id) VALUES (?, (SELECT count(*) + 1 FROM social_showcase WHERE user_id = ?), ?)")
                    .params(member.id(), member.id(), novel).update();
        }
    }

    /** The first chapter of the work, which a test marks as read. */
    private long firstChapter(long novel) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'One', now(), '/c/1' FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
    }


    private long novel(String title) {
        return jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, cover_image_url, created_at, updated_at)
                    VALUES (?, 'Writer', '/cover.jpg', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).param(title).query(Long.class).single();
    }

    private Member named(String pseudo) {
        Member member = api.member("x");
        jdbc.sql("UPDATE users SET pseudo = ? WHERE id = ?").params(pseudo, member.id()).update();

        return new Member(member.id(), pseudo, member.token());
    }

    private JsonNode candidate(Member member) throws Exception {
        return api.get(alice, CANDIDATES + "/" + member.id());
    }
}
