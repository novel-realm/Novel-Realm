package com.novelrealm.module.social.follow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.PostgresFunctionCallsGateTest.FunctionCalls;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
public class MemberFollowControllerIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private SocialMembers members;
    private SocialMembers.Member viewer;

    @BeforeEach
    void prepare() {
        members = new SocialMembers(jdbc, mvc);
        viewer = members.member("Viewer");
    }

    @AfterEach
    void clean() {
        members.clean();
    }

    @Test
    @Transactional
    void searchingPastTheFirstPageExcludesBlocksBeforeRankingWithoutCheckingEachMatch() throws Exception {
        jdbc.sql("""
                INSERT INTO users (pseudo, email, created_at, updated_at)
                SELECT 'Reader' || n, n || '@search.test', now(), now() FROM generate_series(1, 100) n
                """).update();
        var blocked = members.exact("Reader");
        members.restrict(blocked, viewer, "BLOCK");
        var checks = new FunctionCalls(jdbc, "social_blocked");

        JsonNode page = members.get(viewer, "/api/members/search?q=reader&cursor=98");

        assertThat(page.get("items")).hasSize(2);
        assertThat(checks.count()).isLessThanOrEqualTo(1L);
    }

    @Test
    void searchRanksExactThenPrefixThenFollowedThenFollowersThenShortest() throws Exception {
        String word = "Rk" + members.tag();
        SocialMembers.Member other = members.exact("x" + word + "b");
        SocialMembers.Member fan = members.exact("x" + word + "fan");
        SocialMembers.Member followed = members.exact("x" + word + "followed");
        SocialMembers.Member prefix = members.exact(word + "aa");
        SocialMembers.Member exact = members.exact(word);
        members.follow(viewer, followed);
        members.follow(fan, viewer);

        JsonNode page = members.get(viewer, "/api/members/search?q=" + word.toLowerCase(Locale.ROOT) + "&limit=3");
        assertThat(SocialMembers.pseudos(page.get("items"), null)).containsExactly(exact.pseudo(), prefix.pseudo(), followed.pseudo());
        assertThat(page.get("nextCursor").asString()).isEqualTo("3");

        JsonNode next = members.get(viewer, "/api/members/search?q=" + word + "&limit=3&cursor=3");
        assertThat(SocialMembers.pseudos(next.get("items"), null)).containsExactly(fan.pseudo(), other.pseudo());
        assertThat(next.get("items").get(0).get("followsYou").asBoolean()).isTrue();
        assertThat(next.get("nextCursor").isNull()).isTrue();
        members.call(viewer, "GET", "/api/members/search?q=" + word + "&cursor=-1", 400);
    }

    @Test
    void theListFilterIgnoresCaseAndAccentsAndMarksFollowersAndPrivateProfiles() throws Exception {
        SocialMembers.Member theo = members.member("Théo_Ink");
        SocialMembers.Member closed = members.member("Closed");
        members.makePrivate(closed);
        members.follow(theo, viewer);
        members.follow(closed, viewer);

        JsonNode filtered = members.get(viewer, "/api/members/" + viewer.id() + "/followers?q=THEO");
        assertThat(SocialMembers.pseudos(filtered.get("items"), null)).containsExactly(theo.pseudo());

        JsonNode all = members.get(viewer, "/api/members/" + viewer.id() + "/followers").get("items");
        assertThat(SocialMembers.pseudos(all, null)).containsExactly(closed.pseudo(), theo.pseudo());
        assertThat(all.get(0).get("privateProfile").asBoolean()).isTrue();
        assertThat(all.get(0).get("followsYou").asBoolean()).isTrue();
        assertThat(all.get(1).get("privateProfile").asBoolean()).isFalse();
        assertThat(all.get(1).get("relation").asString()).isEqualTo("NONE");
    }

    @Test
    void theViewerSeesTheRequestsSentAndASummaryIncludingMutedMembers() throws Exception {
        SocialMembers.Member closed = members.member("Closed");
        SocialMembers.Member first = members.member("First");
        SocialMembers.Member second = members.member("Second");
        SocialMembers.Member muted = members.member("Muted");
        members.follow(viewer, closed, "REQUESTED");
        members.follow(first, viewer, "REQUESTED");
        members.follow(second, viewer, "REQUESTED");
        members.follow(muted, viewer, "REQUESTED");
        members.restrict(viewer, muted, "MUTE");

        JsonNode sent = members.get(viewer, "/api/me/follow-requests/sent").get("items");
        assertThat(SocialMembers.pseudos(sent, null)).containsExactly(closed.pseudo());
        assertThat(sent.get(0).get("relation").asString()).isEqualTo("REQUESTED");

        JsonNode summary = members.get(viewer, "/api/me/follow-requests/summary");
        assertThat(summary.get("received").asLong()).isEqualTo(3);
        assertThat(summary.get("sent").asLong()).isEqualTo(1);
        assertThat(SocialMembers.pseudos(summary.get("faces"), null)).containsExactly(muted.pseudo(), second.pseudo(), first.pseudo());
        assertThat(members.get(closed, "/api/me/follow-requests/summary").get("received").asLong()).isEqualTo(1);
    }

    @Test
    void theFollowersYouKnowAreThoseTheViewerFollows() throws Exception {
        SocialMembers.Member profile = members.member("Profile");
        SocialMembers.Member friend = members.member("Friend");
        SocialMembers.Member stranger = members.member("Stranger");
        members.follow(viewer, friend);
        members.follow(friend, profile);
        members.follow(stranger, profile);

        JsonNode known = members.get(viewer, "/api/members/" + profile.id() + "/followers-you-know").get("items");
        assertThat(SocialMembers.pseudos(known, null)).containsExactly(friend.pseudo());

        JsonNode card = members.get(viewer, "/api/members/" + profile.id() + "/profile");
        assertThat(card.get("knownFollowerCount").asLong()).isEqualTo(1);
        assertThat(SocialMembers.pseudos(card.get("knownFollowers"), null)).isEqualTo(List.of(friend.pseudo()));
        assertThat(card.get("member").get("followsYou").asBoolean()).isFalse();
        assertThat(members.get(profile, "/api/members/" + profile.id() + "/profile").get("knownFollowerCount").asLong()).isZero();
    }

    /** Members written straight to the database for a social test, and the calls they make; {@link #clean()} removes them. */
    public static final class SocialMembers {

        private static final JsonMapper JSON = JsonMapper.shared();

        private final JdbcClient jdbc;
        private final MockMvc mvc;
        private final List<Long> users = new ArrayList<>();
        private final String tag = UUID.randomUUID().toString().substring(0, 6);

        public SocialMembers(JdbcClient jdbc, MockMvc mvc) {
            this.jdbc = jdbc;
            this.mvc = mvc;
        }

        /** A member whose pseudo is {@code name} followed by a tag of this test, so tests never collide. */
        public Member member(String name) {
            return exact(name + tag);
        }

        public Member exact(String pseudo) {
            String email = UUID.randomUUID() + "@example.test";
            long id = jdbc.sql("INSERT INTO users(pseudo, email, bio, created_at, updated_at) VALUES (?, ?, 'Bio', now(), now()) RETURNING id")
                    .params(pseudo, email).query(Long.class).single();
            users.add(id);

            return new Member(id, pseudo, email);
        }

        public String tag() {
            return tag;
        }

        public void follow(Member follower, Member followed, String status) {
            jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status) VALUES (?, ?, ?)")
                    .params(follower.id(), followed.id(), status).update();
        }

        public void follow(Member follower, Member followed) {
            follow(follower, followed, "FOLLOWING");
        }

        public void makePrivate(Member member) {
            jdbc.sql("INSERT INTO social_preference(user_id, private_profile) VALUES (?, true)").param(member.id()).update();
        }

        public void restrict(Member owner, Member member, String kind) {
            jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, ?)").params(owner.id(), member.id(), kind)
                    .update();
        }

        public JsonNode get(Member member, String path) throws Exception {
            return call(member, "GET", path, 200);
        }

        public JsonNode call(Member member, String method, String path, int expected) throws Exception {
            String response = mvc.perform(request(HttpMethod.valueOf(method), path).with(user(member.email())))
                    .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
        }

        /** The pseudos of a page's members, in order; {@code field} names the member inside each item, or is null. */
        public static List<String> pseudos(JsonNode items, @Nullable String field) {
            var pseudos = new ArrayList<String>();
            items.forEach(item -> pseudos.add((field == null ? item : item.get(field)).get("pseudo").asString()));

            return pseudos;
        }

        public void clean() {
            if (!users.isEmpty()) {
                jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
            }
        }

        public record Member(long id, String pseudo, String email) {}
    }
}
