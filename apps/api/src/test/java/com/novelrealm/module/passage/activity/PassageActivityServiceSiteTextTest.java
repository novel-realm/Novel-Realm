package com.novelrealm.module.passage.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.ArgumentCaptor;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.passage.annotation.PassageAnchorService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.ReactionTallyProjection;

/**
 * The reactions of a member reading a chapter on its site, whose text the server never holds, which the site may have
 * moved or edited since a reaction was stored: the app removes a reaction by the anchor it was stored with, and adds
 * one with the anchor of the text the member reads.
 */
class PassageActivityServiceSiteTextTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long SITE_CHAPTER_ID = 4L;
    private static final long HELD_CHAPTER_ID = 5L;
    private static final String HEART = "❤️";
    private static final String BEFORE = BlockHashes.of("Before.");
    private static final String TYPO = BlockHashes.of("She waved, smilling.");
    private static final String FIXED = BlockHashes.of("She waved, smiling.");
    private static final String AFTER = BlockHashes.of("After.");
    private static final Collection<Long> NOBODY = HiddenMembersProjection.none().asParameter();

    private final PassageAnnotationRepository annotationRepository = mock(PassageAnnotationRepository.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final PassageActivityService service = new PassageActivityService(mock(CommunityPolicyService.class),
            annotationRepository, new PassageAnchorService(chapterCatalog), userDirectory,
            mock(CommunityReportService.class), mock(ApplicationEventPublisher.class));

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(userDirectory.hiddenFrom(READER_ID)).thenReturn(HiddenMembersProjection.none());
        when(chapterCatalog.exists(SITE_CHAPTER_ID)).thenReturn(true);
        when(chapterCatalog.exists(HELD_CHAPTER_ID)).thenReturn(true);
    }

    @Test
    void removesTheReactionOfAParagraphTheSiteEditedByTheAnchorItWasStoredWith() {
        Anchor stored = new Anchor(SITE_CHAPTER_ID, 12, TYPO, BEFORE, AFTER);
        PassageAnnotationEntity mine = PassageAnnotationEntity.reaction(READER_ID, stored, HEART);
        when(annotationRepository.findReactions(stored, READER_ID)).thenReturn(List.of(mine));
        when(annotationRepository.tallyReactions(SITE_CHAPTER_ID, READER_ID, NOBODY))
                .thenReturn(List.of(reactions(stored, 2, false)));

        PassageReactionResponse response = service.react(EMAIL, SITE_CHAPTER_ID, request(stored));

        verify(annotationRepository).deleteAll(List.of(mine));
        verify(annotationRepository, never()).save(any());
        assertThat(response.myReactions()).isEmpty();
        assertThat(response.reactions()).containsExactly(new EmojiTallyResponse(HEART, 2));
    }

    @Test
    void addsTheReactionOfTheParagraphAsTheSiteNowHasItBesideTheOneOfItsFormerText() {
        Anchor former = new Anchor(SITE_CHAPTER_ID, 12, TYPO, BEFORE, AFTER);
        Anchor current = new Anchor(SITE_CHAPTER_ID, 12, FIXED, BEFORE, AFTER);
        when(annotationRepository.findReactions(current, READER_ID)).thenReturn(List.of());
        when(annotationRepository.tallyReactions(SITE_CHAPTER_ID, READER_ID, NOBODY))
                .thenReturn(List.of(reactions(former, 3, false), reactions(current, 1, true)));

        PassageReactionResponse response = service.react(EMAIL, SITE_CHAPTER_ID, request(current));

        verify(annotationRepository).save(any());
        assertThat(response.myReactions()).containsExactly(HEART);
        assertThat(response.reactions()).containsExactly(new EmojiTallyResponse(HEART, 1));
    }

    @Test
    void storesTheReactionAtTheIndexTheAppSentOnATextTheSiteMoved() {
        Anchor shifted = new Anchor(HELD_CHAPTER_ID, 2, TYPO, BEFORE, AFTER);
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);
        when(annotationRepository.findReactions(shifted, READER_ID)).thenReturn(List.of());
        when(annotationRepository.tallyReactions(HELD_CHAPTER_ID, READER_ID, NOBODY))
                .thenReturn(List.of(reactions(shifted, 1, true)));

        PassageReactionResponse response = service.react(EMAIL, HELD_CHAPTER_ID, request(shifted));

        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().anchor()).isEqualTo(shifted);
        assertThat(response.myReactions()).containsExactly(HEART);
        assertThat(response.blockIndex()).isEqualTo(2);
    }

    @Test
    void addsTheReactionOfALineOfARunOfIdenticalLinesWithoutRemovingTheOneOnAnotherLine() {
        String ding = BlockHashes.of("[Ding!]");
        Anchor third = new Anchor(SITE_CHAPTER_ID, 3, ding, ding, ding);
        Anchor first = new Anchor(SITE_CHAPTER_ID, 1, ding, ding, ding);
        when(annotationRepository.findReactions(first, READER_ID))
                .thenReturn(List.of(PassageAnnotationEntity.reaction(READER_ID, third, HEART)));
        when(annotationRepository.tallyReactions(SITE_CHAPTER_ID, READER_ID, NOBODY))
                .thenReturn(List.of(reactions(first, 1, true), reactions(third, 1, true)));

        PassageReactionResponse response = service.react(EMAIL, SITE_CHAPTER_ID, request(first));

        verify(annotationRepository).save(any());
        verify(annotationRepository, never()).deleteAll(any());
        assertThat(response.reactions()).containsExactly(new EmojiTallyResponse(HEART, 1));
    }

    @Test
    void removesAReactionOfAnotherTextWithoutStoringOne() {
        Anchor rewritten = new Anchor(HELD_CHAPTER_ID, 1, FIXED, BEFORE, AFTER);
        when(annotationRepository.findReactions(rewritten, READER_ID))
                .thenReturn(List.of(PassageAnnotationEntity.reaction(READER_ID, rewritten, HEART)));

        service.react(EMAIL, HELD_CHAPTER_ID, request(rewritten));

        verify(annotationRepository).deleteAll(any());
        verify(annotationRepository, never()).save(any());
    }

    private static ReactToPassageRequest request(Anchor anchor) {
        return new ReactToPassageRequest(anchor.blockIndex(), HEART, anchor.textHash(), anchor.prevHash(),
                anchor.nextHash(), null);
    }

    private static ReactionTallyProjection reactions(Anchor anchor, long total, boolean mine) {
        return new ReactionTallyProjection() {
            @Override
            public int getBlockIndex() {
                return anchor.blockIndex();
            }

            @Override
            public String getTextHash() {
                return anchor.textHash();
            }

            @Override
            public @Nullable String getPrevHash() {
                return anchor.prevHash();
            }

            @Override
            public @Nullable String getNextHash() {
                return anchor.nextHash();
            }

            @Override
            public String getEmoji() {
                return HEART;
            }

            @Override
            public long getTotal() {
                return total;
            }

            @Override
            public long getMine() {
                return mine ? 1 : 0;
            }
        };
    }
}
