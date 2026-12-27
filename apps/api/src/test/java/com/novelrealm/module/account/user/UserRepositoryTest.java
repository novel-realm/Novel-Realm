package com.novelrealm.module.account.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.PostgresFunctionCallsGateTest.FunctionCalls;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class UserRepositoryTest {

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private UserRepository users;

    @Test
    void theEntityMapsEveryColumnOfTheUsersTable() {
        UserEntity user = new UserEntity("Mapped", "mapped@example.com", null, AuthProviderType.GOOGLE);
        user.setBio("Bio");
        user.setAvatarUrl("https://picture");
        user.setBannerUrl("/uploads/banners/b.png");
        entities.persistAndFlush(user);
        entities.clear();

        UserEntity loaded = users.findByEmail("mapped@example.com").orElseThrow();

        assertThat(loaded.getProvider()).isEqualTo(AuthProviderType.GOOGLE);
        assertThat(loaded.getPassword()).isNull();
        assertThat(loaded.getBio()).isEqualTo("Bio");
        assertThat(loaded.getAvatarUrl()).isEqualTo("https://picture");
        assertThat(loaded.getBannerUrl()).isEqualTo("/uploads/banners/b.png");
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void aPseudoIsTakenWhateverItsCaseExceptByTheMemberWhoGoesByIt() {
        UserEntity owner = entities.persistAndFlush(
                new UserEntity("PhoneTest", "owner@example.com", null, AuthProviderType.LOCAL));

        assertThat(users.existsByPseudoIgnoreCase("phonetest")).isTrue();
        assertThat(users.existsByPseudoIgnoreCase("PHONETEST")).isTrue();
        assertThat(users.existsByPseudoIgnoreCase("PhoneTest2")).isFalse();
        assertThat(users.existsByPseudoIgnoreCaseAndIdNot("phonetest", owner.getId())).isFalse();
        assertThat(users.existsByPseudoIgnoreCaseAndIdNot("phonetest", owner.getId() + 1)).isTrue();
    }

    @Test
    void anAccountIsFoundWhateverTheCaseOfItsStoredEmailAndOfTheLookup() {
        Long legacy = legacyAccount("Legacy@Example.com");

        assertThat(users.findByEmail("legacy@example.com")).map(UserEntity::getId).contains(legacy);
        assertThat(users.findByEmail("LEGACY@example.COM")).map(UserEntity::getId).contains(legacy);
        assertThat(users.existsByEmail("legacy@EXAMPLE.com")).isTrue();
        assertThat(users.visibleProfile("legacy@example.com", legacy)).map(UserEntity::getId).contains(legacy);
    }

    @Test
    void theDatabaseRefusesASecondAccountWhoseEmailDiffersOnlyByCase() {
        legacyAccount("Twin@Example.com");

        assertThatThrownBy(() -> legacyAccount("twin@example.com")).hasStackTraceContaining("users_email_lower_key");
    }

    @Test
    void aNewAccountStoresItsEmailInLowercaseWithoutItsSpaces() {
        UserEntity user = entities.persistAndFlush(
                new UserEntity("Spaced", " Spaced@Example.COM ", "hash", AuthProviderType.LOCAL));

        assertThat(user.getEmail()).isEqualTo("spaced@example.com");
    }

    @Test
    void theSessionsOfANewAccountStartAtItsCreationAndRestartWithEachPasswordChange() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        UserEntity user = entities.persistAndFlush(new UserEntity("Session", "session@example.com", "hash",
                AuthProviderType.LOCAL));
        Instant created = users.findSessionsValidFromByEmail("Session@Example.com").orElseThrow();

        user.replacePassword("new hash");
        entities.persistAndFlush(user);

        assertThat(created).isAfterOrEqualTo(before);
        assertThat(users.findSessionsValidFromByEmail("session@example.com")).get(InstanceOfAssertFactories.INSTANT)
                .isAfter(created);
    }

    @Test
    void theSessionsOfAnAccountThatPredatesThemAreValidSinceTheEpochAndAnUnknownAddressHasNone() {
        legacyAccount("Older@Example.com");

        assertThat(users.findSessionsValidFromByEmail("older@example.com")).contains(Instant.EPOCH);
        assertThat(users.findSessionsValidFromByEmail("nobody@example.com")).isEmpty();
    }

    @Test
    void theMentionCandidatesStartingWithTheQueryComeFirstThenAWordStartingWithItThenAnyOther() {
        long requester = user("Requester");
        user("Zalicia");
        user("MaryAlison");
        user("ALINE");
        user("jean-alix");
        user("Alice");
        user("Bob");

        assertThat(pseudos(users.findMentionCandidates("ali", List.of(), requester, 8)))
                .containsExactly("Alice", "ALINE", "jean-alix", "MaryAlison", "Zalicia");
    }

    @Test
    void mentionLookupChecksRestrictionsOnceForAllMatchingNames(@Autowired JdbcClient jdbc) {
        long requester = user("Requester");
        jdbc.sql("""
                INSERT INTO users (pseudo, email, created_at, updated_at)
                SELECT 'Reader' || n, n || '@example.com', now(), now() FROM generate_series(1, 100) n
                """).update();
        var checks = new FunctionCalls(jdbc, "social_hidden");

        assertThat(users.findMentionCandidates("read", List.of(), requester, 8)).hasSize(8);
        assertThat(checks.count()).isLessThanOrEqualTo(1L);
    }

    @Test
    void aMutedMemberAppearsOnRequestButStaysOutOfMentionSuggestions() {
        long requester = user("Requester");
        long muted = user("Muted");
        entities.getEntityManager().createNativeQuery("""
                INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (:viewer, :member, 'MUTE')
                """).setParameter("viewer", requester).setParameter("member", muted).executeUpdate();

        assertThat(pseudos(users.findMembers("Mute", requester, 8))).containsExactly("Muted");
        assertThat(users.findMentionCandidates("Mute", List.of(muted), requester, 8)).isEmpty();
        assertThat(users.hiddenFrom(requester)).containsExactly(muted);
        assertThat(users.hiddenFrom(muted)).isEmpty();
    }

    @Test
    void theMentionCandidatesIgnoreTheAccentsOfThePseudoAndOfTheQuery() {
        long requester = user("Requester");
        user("Élodie");
        user("Elonore");
        user("Kévin");

        assertThat(pseudos(users.findMentionCandidates("elo", List.of(), requester, 8)))
                .containsExactly("Élodie", "Elonore");
        assertThat(pseudos(users.findMentionCandidates("ÉLO", List.of(), requester, 8)))
                .containsExactly("Élodie", "Elonore");
        assertThat(pseudos(users.findMentionCandidates("kevi", List.of(), requester, 8))).containsExactly("Kévin");
    }

    @Test
    void theClosestPeopleComeFirstWithinEachBandButNeverBeforeABetterMatch() {
        long requester = user("Requester");
        user("Alba");
        long alpha = user("Alpha");
        long malt = user("Malt");
        long salsa = user("Salsa");

        List<UserEntity> candidates = users.findMentionCandidates("al", List.of(salsa, malt, alpha), requester, 8);

        assertThat(pseudos(candidates)).containsExactly("Alpha", "Alba", "Salsa", "Malt");
    }

    @Test
    void anEmptyQueryOffersTheClosestPeopleAloneInTheirOrderNeverTheRequesterAndNoMoreThanTheLimit() {
        long requester = user("Requester");
        long first = user("First");
        long second = user("Second");
        long third = user("Third");
        user("Stranger");

        List<UserEntity> candidates =
                users.findMentionCandidates(" ", List.of(second, requester, first, third), requester, 2);

        assertThat(pseudos(candidates)).containsExactly("Second", "First");
    }

    @Test
    void memberSearchTreatsWildcardsAndBackslashesAsLiteralCharacters() {
        long requester = user("Requester");
        user("snake_case");
        user("snakeXcase");
        user("100%");
        user("1000");
        user("Écho\\Page");
        user("ÉchoPage");

        assertThat(pseudos(users.findMentionCandidates("e_c", List.of(), requester, 8))).containsExactly("snake_case");
        assertThat(pseudos(users.findMentionCandidates("0%", List.of(), requester, 8))).containsExactly("100%");
        assertThat(pseudos(users.findMembers("É_C", requester, 8))).containsExactly("snake_case");
        assertThat(pseudos(users.findMembers("0%", requester, 8))).containsExactly("100%");
        assertThat(pseudos(users.findMembers("echo\\p", requester, 8))).containsExactly("Écho\\Page");
    }

    private long user(String pseudo) {
        UserEntity user = new UserEntity(pseudo, pseudo.toLowerCase(Locale.ROOT) + "@example.com", "hash",
                AuthProviderType.LOCAL);

        return entities.persistAndFlush(user).getId();
    }

    /** An account created before the emails were stored in lowercase. */
    private Long legacyAccount(String email) {
        Object id = entities.getEntityManager().createNativeQuery("""
                INSERT INTO users (pseudo, email, password, provider, created_at, updated_at)
                VALUES (gen_random_uuid(), :email, 'hash', 'LOCAL', now(), now()) RETURNING id
                """).setParameter("email", email).getSingleResult();

        return ((Number) id).longValue();
    }

    private static List<String> pseudos(List<UserEntity> candidates) {
        return candidates.stream().map(UserEntity::getPseudo).toList();
    }
}
