package com.novelrealm.module.social.suggestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.social.follow.MemberFollowControllerIntegrationTest.SocialMembers.Member;
import com.novelrealm.module.social.follow.MemberFollowControllerIntegrationTest.SocialMembers;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class MemberSuggestionControllerIntegrationTest {

    private static final String SUGGESTIONS = "/api/members/suggestions?limit=50";

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private SocialMembers members;
    private Member viewer;
    private long reading;
    private long planned;

    @BeforeEach
    void prepare() {
        members = new SocialMembers(jdbc, mvc);
        viewer = members.member("Viewer");
        reading = novel("Reading");
        planned = novel("Planned");
        MemberRows rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(reading));
        rows.library(viewer.id(), rows.edition(planned));
        rows.read(viewer.id(), firstChapter(reading));
    }

    @AfterEach
    void clean() {
        members.clean();
        Works.remove(jdbc, List.of(reading, planned));
    }

    @Test
    void eachReaderComesWithItsStrongestReason() throws Exception {
        Member shelf = members.member("Shelf");
        showcase(shelf, reading);
        showcase(shelf, planned);
        Member closed = members.member("Closed");
        members.makePrivate(closed);
        jdbc.sql("INSERT INTO review(user_id, novel_id, rating, created_at, updated_at) VALUES (?, ?, 5, now(), now())")
                .params(closed.id(), reading).update();
        members.follow(closed, viewer);
        Member friend = members.member("Friend");
        Member friendOfFriend = members.member("Far");
        members.follow(viewer, friend);
        members.follow(friend, friendOfFriend);
        Member hidden = members.member("Hidden");
        MemberRows rows = new MemberRows(jdbc);
        long category = rows.category(hidden.id(), "Mine");
        rows.file(hidden.id(), rows.library(hidden.id(), rows.edition(reading)), category);
        jdbc.sql("INSERT INTO social_shared_shelf(user_id, shelf_id) VALUES (?, ?)").params(hidden.id(), category).update();

        Map<String, JsonNode> reasons = reasons();

        assertThat(reasons.keySet()).containsExactlyInAnyOrder(shelf.pseudo(), closed.pseudo(), friendOfFriend.pseudo());
        JsonNode sharedNovels = Objects.requireNonNull(reasons.get(shelf.pseudo()));
        JsonNode followsYou = Objects.requireNonNull(reasons.get(closed.pseudo()));
        JsonNode followedBy = Objects.requireNonNull(reasons.get(friendOfFriend.pseudo()));
        assertThat(sharedNovels.get("kind").asString()).isEqualTo("SHARED_NOVELS");
        assertThat(sharedNovels.get("novelCount").asLong()).isEqualTo(2);
        assertThat(sharedNovels.get("novels").get(0).get("title").asString()).isEqualTo("Reading");
        assertThat(sharedNovels.at("/novels/0/novelRef/novelId").asLong()).isEqualTo(reading);
        assertThat(followsYou.get("kind").asString()).isEqualTo("FOLLOWS_YOU");
        assertThat(followsYou.get("novels").size()).isZero();
        assertThat(followedBy.get("kind").asString()).isEqualTo("FOLLOWED_BY");
        assertThat(followedBy.get("faces").get(0).get("pseudo").asString()).isEqualTo(friend.pseudo());
    }

    @Test
    void reportingAloneKeepsSuggestionsWhileFollowingRequestingBlockingMutingOrDismissingRemovesThem() throws Exception {
        Member followed = reader("Followed");
        Member requested = reader("Requested");
        Member blocker = reader("Blocker");
        Member muted = reader("Muted");
        Member reported = reader("Reported");
        Member dismissed = reader("Dismissed");
        Member kept = reader("Kept");
        members.follow(viewer, followed);
        members.follow(viewer, requested, "REQUESTED");
        members.restrict(blocker, viewer, "BLOCK");
        members.restrict(viewer, muted, "MUTE");
        jdbc.sql("INSERT INTO social_report(reporter_id, member_id, target_id, kind, reason_code) VALUES (?, ?, ?, 'MEMBER', 'SPAM')")
                .params(viewer.id(), reported.id(), reported.id()).update();
        String dismissal = "/api/me/suggestion-dismissals/" + dismissed.id();
        members.call(viewer, "PUT", dismissal, 204);
        members.call(viewer, "PUT", dismissal, 204);

        assertThat(reasons().keySet()).containsExactlyInAnyOrder(kept.pseudo(), reported.pseudo());

        members.call(viewer, "DELETE", dismissal, 204);
        members.call(viewer, "DELETE", dismissal, 204);
        assertThat(reasons().keySet()).containsExactlyInAnyOrder(kept.pseudo(), reported.pseudo(), dismissed.pseudo());
        members.call(viewer, "PUT", "/api/me/suggestion-dismissals/0", 404);
    }

    @Test
    void pagingStopsAtTheHundredthSuggestion() throws Exception {
        reader("Kept");

        JsonNode past = members.get(viewer, "/api/members/suggestions?cursor=100");
        assertThat(past.get("items").size()).isZero();
        assertThat(past.get("nextCursor").isNull()).isTrue();
        assertThat(members.get(viewer, "/api/members/suggestions?cursor=99&limit=5").get("nextCursor").isNull()).isTrue();
    }

    @Test
    void readersCloseToAProfileAreThoseItsFollowersAlsoFollow() throws Exception {
        Member profile = members.member("Profile");
        Member near = members.member("Near");

        for (String name : new String[] {"One", "Two"}) {
            Member fan = members.member(name);
            members.follow(fan, profile);
            members.follow(fan, near);
        }

        JsonNode similar = members.get(viewer, "/api/members/" + profile.id() + "/suggestions");
        assertThat(SocialMembers.pseudos(similar, "member")).contains(near.pseudo()).doesNotContain(profile.pseudo());
    }

    private Map<String, JsonNode> reasons() throws Exception {
        var reasons = new LinkedHashMap<String, JsonNode>();
        members.get(viewer, SUGGESTIONS).get("items").forEach(item -> {
            String pseudo = item.get("member").get("pseudo").asString();

            if (pseudo.endsWith(members.tag())) {
                reasons.put(pseudo, item.get("reason"));
            }
        });

        return reasons;
    }

    private Member reader(String name) {
        Member member = members.member(name);
        showcase(member, reading);

        return member;
    }

    private void showcase(Member member, long novel) {
        jdbc.sql("INSERT INTO social_showcase(user_id, position, novel_id) VALUES (?, (SELECT count(*) + 1 FROM social_showcase WHERE user_id = ?), ?)")
                .params(member.id(), member.id(), novel).update();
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
}
