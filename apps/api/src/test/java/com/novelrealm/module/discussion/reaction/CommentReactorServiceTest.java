package com.novelrealm.module.discussion.reaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.SourceKind;

@DataJpaTest
@Import({PostgresContainerConfiguration.class, com.novelrealm.module.account.directory.CommunityPolicyService.class, CommentReactionService.class, CommentReactorService.class,
        UserDirectoryService.class})
class CommentReactorServiceTest {

    private static final long MESSAGE_ID = 7L;
    private static final String FIRE = "🔥";
    private static final String HEART = "❤️";

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private CommentReactionService reactions;

    @Autowired
    private CommentReactorService reactors;

    @Test
    void listsEachReactionWithItsAuthorAndMarksTheReaderOwn() {
        long alice = reader("alice");
        long bob = reader("bob");
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, alice, HEART);
        reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, bob, FIRE);
        reactions.toggle(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, bob, HEART);

        assertThat(reactors.reactors(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, bob)).containsExactly(
                new ReactorResponse(FIRE, bob, "bob", null, true, false),
                new ReactorResponse(HEART, alice, "alice", null, false, false));
    }

    @Test
    void listsNobodyOnAMessageWithoutReaction() {
        assertThat(reactors.reactors(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, reader("alice"))).isEmpty();
    }

    private long reader(String pseudo) {
        return ((Number) entities.getEntityManager()
                .createNativeQuery("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                        """)
                .setParameter("pseudo", pseudo)
                .setParameter("email", pseudo + "@example.com")
                .getSingleResult()).longValue();
    }
}
