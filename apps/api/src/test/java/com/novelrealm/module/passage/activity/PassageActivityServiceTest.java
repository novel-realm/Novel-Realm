package com.novelrealm.module.passage.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.passage.annotation.PassageAnchorService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.CommentTallyProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.ReactionTallyProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class PassageActivityServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long CHAPTER_ID = 4L;
    private static final String HEART = "❤️";
    private static final String FIRE = "🔥";
    /** The heart as stored before the emojis were qualified, without its emoji presentation selector. */
    private static final String BARE_HEART = "\u2764";
    private static final String MOVED_HASH = BlockHashes.of("Moved line");
    private static final String OPENING_HASH = BlockHashes.of("Opening line");
    private static final String OTHER_HASH = BlockHashes.of("Other line");
    /** A chapter whose first and last blocks hold the same text, as scene separators do. */
    private static final long TWIN_CHAPTER_ID = 5L;
    private static final String TWIN_HASH = BlockHashes.of("Twin line");
    private static final Collection<Long> NOBODY = HiddenMembersProjection.none().asParameter();

    private final PassageAnnotationRepository annotationRepository = mock(PassageAnnotationRepository.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PassageActivityService service = new PassageActivityService(mock(CommunityPolicyService.class),
            annotationRepository, new PassageAnchorService(chapterCatalog), userDirectory,
            mock(CommunityReportService.class), events);

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(userDirectory.hiddenFrom(READER_ID)).thenReturn(HiddenMembersProjection.none());
        when(chapterCatalog.exists(CHAPTER_ID)).thenReturn(true);
        when(chapterCatalog.exists(TWIN_CHAPTER_ID)).thenReturn(true);
    }

    @Test
    void placesTheActivityAtTheIndexEachAnchorWasWrittenAtAndOrphansNoComment() {
        when(annotationRepository.tallyComments(CHAPTER_ID, NOBODY, List.of())).thenReturn(List.of(
                comments(0, MOVED_HASH, 2), comments(1, BlockHashes.of("Gone line"), 3)));
        when(annotationRepository.tallyReactions(CHAPTER_ID, READER_ID, NOBODY)).thenReturn(List.of(
                reactionsOnTheMovedLine(FIRE, 1, false), reactionsOnTheMovedLine(HEART, 4, true)));

        ChapterActivityResponse activity = service.activity(EMAIL, CHAPTER_ID);

        assertThat(activity.orphanedComments()).isZero();
        assertThat(activity.blocks()).containsExactly(
                new BlockActivityResponse(0, 2, List.of(new EmojiTallyResponse(HEART, 4), new EmojiTallyResponse(FIRE, 1)),
                        List.of(HEART)),
                new BlockActivityResponse(1, 3, List.of(), List.of()));
    }

    @Test
    void putsAnEmojiTheReaderHadNotPutOnTheBlock() {
        Anchor anchor = new Anchor(CHAPTER_ID, 1, MOVED_HASH, OPENING_HASH, null);
        when(annotationRepository.findReactions(anchor, READER_ID)).thenReturn(List.of());
        when(annotationRepository.tallyReactions(CHAPTER_ID, READER_ID, NOBODY)).thenReturn(List.of(
                reactionsOnTheMovedLine(HEART, 2, false),
                reactions(new Passage(1, MOVED_HASH, OPENING_HASH, null), new Tally(HEART, 1, true))));
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        PassageReactionResponse response = service.react(EMAIL, CHAPTER_ID, request(anchor, HEART));

        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().anchor()).isEqualTo(anchor);
        assertThat(saved.getValue().getEmoji()).isEqualTo(HEART);
        assertThat(response).isEqualTo(
                new PassageReactionResponse(1, List.of(HEART), List.of(new EmojiTallyResponse(HEART, 1)), MOVED_HASH,
                        OPENING_HASH, null));
    }

    @Test
    void removesAnEmojiTheReaderHadAlreadyPutOnTheBlock() {
        PassageAnnotationEntity existing = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(CHAPTER_ID, 1, MOVED_HASH, null, null), HEART);
        when(annotationRepository.findReactions(any(), any())).thenReturn(List.of(existing));

        PassageReactionResponse response = service.react(EMAIL, CHAPTER_ID, request(existing.anchor(), HEART));

        verify(annotationRepository).deleteAll(List.of(existing));
        verify(annotationRepository, never()).save(any());
        assertThat(response.reactions()).isEmpty();
    }

    @Test
    void keepsAnEmojiAskedForAgainAfterItsAnswerWasLost() {
        PassageAnnotationEntity existing = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(CHAPTER_ID, 1, MOVED_HASH, null, null), HEART);
        when(annotationRepository.findReactions(any(), any())).thenReturn(List.of(existing));
        ReactToPassageRequest toggled = request(existing.anchor(), HEART);

        service.react(EMAIL, CHAPTER_ID, new ReactToPassageRequest(toggled.blockIndex(), HEART, toggled.textHash(),
                toggled.prevHash(), toggled.nextHash(), true));

        verify(annotationRepository, never()).deleteAll(any());
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void putsTheEmojiOnABlockWhoseTwinAlreadyHoldsIt() {
        PassageAnnotationEntity onTheFirstTwin = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(TWIN_CHAPTER_ID, 0, TWIN_HASH, null, null), FIRE);
        when(annotationRepository.findReactions(any(), any())).thenReturn(List.of(onTheFirstTwin));
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        service.react(EMAIL, TWIN_CHAPTER_ID, new ReactToPassageRequest(2, FIRE, TWIN_HASH, OTHER_HASH, null, null));

        verify(annotationRepository).save(saved.capture());
        verify(annotationRepository, never()).deleteAll(any());
        assertThat(saved.getValue().anchor()).isEqualTo(new Anchor(TWIN_CHAPTER_ID, 2, TWIN_HASH, OTHER_HASH, null));
    }

    @Test
    void removesOnlyTheReactionStoredWithTheAnchorTheAppSent() {
        PassageAnnotationEntity stored = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(TWIN_CHAPTER_ID, 0, TWIN_HASH, null, null), FIRE);
        PassageAnnotationEntity onTheOtherTwin = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(TWIN_CHAPTER_ID, 1, TWIN_HASH, null, null), FIRE);
        when(annotationRepository.findReactions(any(), any())).thenReturn(List.of(stored, onTheOtherTwin));

        service.react(EMAIL, TWIN_CHAPTER_ID, request(stored.anchor(), FIRE));

        verify(annotationRepository).deleteAll(List.of(stored));
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void locksTheReaderBeforeLookingForTheReaction() {
        Anchor anchor = new Anchor(CHAPTER_ID, 1, MOVED_HASH, OPENING_HASH, null);
        InOrder order = inOrder(userDirectory, annotationRepository);

        service.react(EMAIL, CHAPTER_ID, request(anchor, HEART));

        order.verify(userDirectory).lockWriter(READER_ID);
        order.verify(annotationRepository).findReactions(anchor, READER_ID);
        order.verify(annotationRepository).save(any());
    }

    @Test
    void listsAnEmojiOfTheReaderOnceWhenTwoOfItsAnchorsWereWrittenAtTheBlock() {
        when(annotationRepository.tallyComments(TWIN_CHAPTER_ID, NOBODY, List.of())).thenReturn(List.of());
        when(annotationRepository.tallyReactions(TWIN_CHAPTER_ID, READER_ID, NOBODY)).thenReturn(List.of(
                reactions(0, TWIN_HASH, FIRE, 1, true), reactions(0, OTHER_HASH, FIRE, 1, true)));

        ChapterActivityResponse activity = service.activity(EMAIL, TWIN_CHAPTER_ID);

        assertThat(activity.blocks()).containsExactly(new BlockActivityResponse(
                0, 0, List.of(new EmojiTallyResponse(FIRE, 2)), List.of(FIRE)));
    }

    @Test
    void leavesAnotherEmojiOfTheReaderOnTheBlock() {
        Anchor anchor = new Anchor(CHAPTER_ID, 1, MOVED_HASH, OPENING_HASH, null);
        when(annotationRepository.findReactions(anchor, READER_ID))
                .thenReturn(List.of(PassageAnnotationEntity.reaction(READER_ID, anchor, FIRE)));

        service.react(EMAIL, CHAPTER_ID, request(anchor, HEART));

        verify(annotationRepository).save(any());
        verify(annotationRepository, never()).deleteAll(any());
    }

    @Test
    void removesTheEmojiTheReaderStoredWithoutItsPresentationSelector() {
        PassageAnnotationEntity storedBare = PassageAnnotationEntity.reaction(
                READER_ID, new Anchor(CHAPTER_ID, 1, MOVED_HASH, null, null), BARE_HEART);
        when(annotationRepository.findReactions(any(), any())).thenReturn(List.of(storedBare));

        service.react(EMAIL, CHAPTER_ID, request(storedBare.anchor(), HEART));

        verify(annotationRepository).deleteAll(List.of(storedBare));
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void countsTheBareAndTheQualifiedFormsOfAnEmojiAsOne() {
        when(annotationRepository.tallyComments(CHAPTER_ID, NOBODY, List.of())).thenReturn(List.of());
        when(annotationRepository.tallyReactions(CHAPTER_ID, READER_ID, NOBODY)).thenReturn(List.of(
                reactionsOnTheMovedLine(BARE_HEART, 1, true), reactionsOnTheMovedLine(HEART, 2, false)));

        ChapterActivityResponse activity = service.activity(EMAIL, CHAPTER_ID);

        assertThat(activity.blocks()).containsExactly(new BlockActivityResponse(
                0, 0, List.of(new EmojiTallyResponse(HEART, 3)), List.of(HEART)));
    }

    @Test
    void givesTheActivityOfEachStoredAnchorForTheAppAndOfEachIndexItWasWrittenAt() {
        Passage withNeighbours = new Passage(1, MOVED_HASH, OPENING_HASH, null);
        Passage writtenBefore = new Passage(1, MOVED_HASH, null, null);
        Passage gone = new Passage(0, BlockHashes.of("Gone line"), null, OPENING_HASH);
        when(annotationRepository.tallyComments(CHAPTER_ID, NOBODY, List.of())).thenReturn(List.of(
                comments(withNeighbours, 2), comments(gone, 3), comments(writtenBefore, 1)));
        when(annotationRepository.tallyReactions(CHAPTER_ID, READER_ID, NOBODY))
                .thenReturn(List.of(reactions(withNeighbours, new Tally(HEART, 4, true))));

        ChapterActivityResponse activity = service.activity(EMAIL, CHAPTER_ID);

        assertThat(activity.passages()).containsExactly(
                new PassageActivityResponse(0, gone.textHash(), null, OPENING_HASH, 3, List.of(), List.of()),
                new PassageActivityResponse(1, MOVED_HASH, null, null, 1, List.of(), List.of()),
                new PassageActivityResponse(1, MOVED_HASH, OPENING_HASH, null, 2,
                        List.of(new EmojiTallyResponse(HEART, 4)), List.of(HEART)));
        assertThat(activity.blocks()).containsExactly(new BlockActivityResponse(0, 3, List.of(), List.of()),
                new BlockActivityResponse(1, 3, List.of(new EmojiTallyResponse(HEART, 4)), List.of(HEART)));
        assertThat(activity.orphanedComments()).isZero();
    }

    @Test
    void reactsOnTheAnchorTheAppSentAndAnswersIt() {
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        PassageReactionResponse response = service.react(EMAIL, CHAPTER_ID,
                new ReactToPassageRequest(1, HEART, MOVED_HASH, OPENING_HASH, null, null));

        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().anchor()).isEqualTo(new Anchor(CHAPTER_ID, 1, MOVED_HASH, OPENING_HASH, null));
        assertThat(response.textHash()).isEqualTo(MOVED_HASH);
        assertThat(response.prevHash()).isEqualTo(OPENING_HASH);
        assertThat(response.nextHash()).isNull();
    }

    @Test
    void refusesAReactionWithoutTheHashOfItsBlockSinceTheServerHoldsNoTextToFindIt() {
        assertThatThrownBy(() -> service.react(EMAIL, CHAPTER_ID, new ReactToPassageRequest(1, HEART, null, null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER));
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void anEmojiPutOnABlockOrTakenOffTellsTheReadersOfTheChapter() {
        Anchor anchor = new Anchor(CHAPTER_ID, 1, MOVED_HASH, OPENING_HASH, null);

        service.react(EMAIL, CHAPTER_ID, request(anchor, HEART));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT));

        when(annotationRepository.findReactions(anchor, READER_ID))
                .thenReturn(List.of(PassageAnnotationEntity.reaction(READER_ID, anchor, HEART)));
        service.react(EMAIL, CHAPTER_ID, request(anchor, HEART));

        verify(events, times(2)).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT));
    }

    @Test
    void refusesAReactionThatIsNotAnEmoji() {
        assertThatThrownBy(() -> service.react(EMAIL, CHAPTER_ID, new ReactToPassageRequest(1, "nice", MOVED_HASH, null,
                null, null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.INVALID_EMOJI);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    private static ReactToPassageRequest request(Anchor anchor, String emoji) {
        return new ReactToPassageRequest(anchor.blockIndex(), emoji, anchor.textHash(), anchor.prevHash(),
                anchor.nextHash(), null);
    }

    private static CommentTallyProjection comments(int blockIndex, String textHash, long total) {
        return comments(new Passage(blockIndex, textHash, null, null), total);
    }

    private static CommentTallyProjection comments(Passage passage, long total) {
        return new CommentTallyProjection() {
            @Override
            public int getBlockIndex() {
                return passage.blockIndex();
            }

            @Override
            public String getTextHash() {
                return passage.textHash();
            }

            @Override
            public @Nullable String getPrevHash() {
                return passage.prevHash();
            }

            @Override
            public @Nullable String getNextHash() {
                return passage.nextHash();
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    /** Reactions stored when the moved line was the first block. */
    private static ReactionTallyProjection reactionsOnTheMovedLine(String emoji, long total, boolean mine) {
        return reactions(0, MOVED_HASH, emoji, total, mine);
    }

    private static ReactionTallyProjection reactions(
            int blockIndex, String textHash, String emoji, long total, boolean mine) {
        return reactions(new Passage(blockIndex, textHash, null, null), new Tally(emoji, total, mine));
    }

    private static ReactionTallyProjection reactions(Passage passage, Tally tally) {
        return new ReactionTallyProjection() {
            @Override
            public int getBlockIndex() {
                return passage.blockIndex();
            }

            @Override
            public String getTextHash() {
                return passage.textHash();
            }

            @Override
            public @Nullable String getPrevHash() {
                return passage.prevHash();
            }

            @Override
            public @Nullable String getNextHash() {
                return passage.nextHash();
            }

            @Override
            public String getEmoji() {
                return tally.emoji();
            }

            @Override
            public long getTotal() {
                return tally.total();
            }

            @Override
            public long getMine() {
                return tally.mine() ? 1 : 0;
            }
        };
    }

    private record Passage(int blockIndex, String textHash, @Nullable String prevHash, @Nullable String nextHash) {
    }

    private record Tally(String emoji, long total, boolean mine) {
    }
}
