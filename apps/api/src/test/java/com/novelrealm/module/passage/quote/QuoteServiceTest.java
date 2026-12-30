package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorServiceTest.FixedLocators;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.anchor.QuoteAnchorService;
import com.novelrealm.module.passage.anchor.QuoteCatalogService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.passage.annotation.OwnedQuoteService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.print.CurrentCardService;
import com.novelrealm.module.passage.quotecard.print.PrintedPassageService;
import com.novelrealm.module.passage.quotecard.print.QuotePrintCleanupService;
import com.novelrealm.platform.web.ApiException;

/** The quotes a reader keeps of the text the app selected, which the server never holds. */
class QuoteServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long CHAPTER_ID = 4L;
    private static final long NOVEL_ID = 7L;
    private static final ChapterResponse CHAPTER =
            new ChapterResponse(CHAPTER_ID, NOVEL_ID, NOVEL_ID, 2, "The duel", "/c/2", Instant.EPOCH);
    private static final NovelResponse NOVEL =
            new NovelResponse(NOVEL_ID, "Blades", "Author", "https://covers/blades.png", Instant.EPOCH);
    private static final String OPENING = BlockHashes.of("Opening");
    private static final String BLADE = BlockHashes.of("She drew her blade.");
    private static final String STEEL = BlockHashes.of("Steel rang.");
    private static final String RANGE = BlockHashes.of(BLADE + STEEL);

    private final QuoteRepository quoteRepository = mock(QuoteRepository.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final NovelCatalogService novelCatalog = mock(NovelCatalogService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final FixedLocators locators = new FixedLocators();
    private final PassageAnnotationRepository annotations = mock(PassageAnnotationRepository.class);
    private final OwnedQuoteService cards = new OwnedQuoteService(mock(JdbcClient.class), userDirectory, annotations,
            mock(CommunityPolicyService.class));
    private final QuoteService service = new QuoteService(quoteRepository, userDirectory,
            new CreationReceiptService(mock(JdbcClient.class)),
            new QuoteCollectionService(quoteRepository, userDirectory, mock(CurrentCardService.class),
                    new QuoteCatalogService(chapterCatalog, novelCatalog, locators.service())));

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(chapterCatalog.requireChapter(CHAPTER_ID)).thenReturn(CHAPTER);
        when(novelCatalog.requireNovel(NOVEL_ID)).thenReturn(NOVEL);
        when(quoteRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void keepsTheTextTheAppSelectedWithTheAnchorOfItsBlock() {
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        QuoteResponse response = service.create(EMAIL, CHAPTER_ID, null, oneBlock(" drew her blade. ")).quote();

        verify(quoteRepository).save(saved.capture());
        assertThat(saved.getValue().anchor()).isEqualTo(new Anchor(CHAPTER_ID, 1, BLADE, OPENING, null));
        assertThat(saved.getValue().getEndOffset()).isEqualTo(19);
        assertThat(saved.getValue().getQuoteSpan()).isNull();
        assertThat(response.quotedText()).isEqualTo("drew her blade.");
        assertThat(response.novelTitle()).isEqualTo("Blades");
        assertThat(response.chapterNumber()).isEqualTo(2);
    }

    @Test
    void keepsASelectionOverSeveralBlocksWithTheHashOfItsRange() {
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);
        CreateQuoteRequest twoBlocks = new CreateQuoteRequest(1, 4, 5, 2, "drew her blade.\n\nSteel", BLADE, OPENING,
                STEEL, RANGE);

        QuoteResponse response = service.create(EMAIL, CHAPTER_ID, null, twoBlocks).quote();

        verify(quoteRepository).save(saved.capture());
        assertThat(saved.getValue().getQuoteSpan()).isEqualTo(new QuoteSpan(2, RANGE));
        assertThat(response.quotedText()).isEqualTo("drew her blade.\n\nSteel");
    }

    @Test
    void locatesTheQuoteKeptInTheEditionOfItsChapter() {
        var chapter = locators.chapter(CHAPTER_ID, NOVEL_ID, 70L);

        QuoteResponse response = service.create(EMAIL, CHAPTER_ID, null, oneBlock("drew her blade.")).quote();

        assertThat(response.chapterRef()).isEqualTo(chapter);
        assertThat(response.novelRef()).isEqualTo(locators.editionOf(CHAPTER_ID));
    }

    @Test
    void reusesAQuoteAtTheSameOffsetsOnlyWhileTheWordsStillMatch() {
        PassageAnnotationEntity kept = PassageAnnotationEntity.quote(READER_ID,
                new Anchor(CHAPTER_ID, 1, BLADE, OPENING, null), new Quotation(4, 19, "drew her blade.", null));
        ReflectionTestUtils.setField(kept, "id", 9L);
        when(quoteRepository.findSameRange(new QuoteRepository.QuotedRange(READER_ID, CHAPTER_ID, 1, 4, 19)))
                .thenReturn(List.of(kept));

        QuoteService.QuoteCreation creation = service.create(EMAIL, CHAPTER_ID, null, oneBlock("drew her blade."));

        assertThat(creation.created()).isFalse();
        assertThat(creation.quote().id()).isEqualTo(9L);
        assertThat(creation.quote().quotedText()).isEqualTo("drew her blade.");
        verify(quoteRepository, never()).save(any());

        var corrected = new CreateQuoteRequest(1, 4, 19, null, "drew her sword.",
                BlockHashes.of("She drew her sword."), OPENING, null, null);
        var another = service.create(EMAIL, CHAPTER_ID, null, corrected);

        assertThat(another.created()).isTrue();
        assertThat(another.quote().quotedText()).isEqualTo("drew her sword.");
        assertThat(kept.getQuotedText()).isEqualTo("drew her blade.");
    }

    @Test
    void keepsANewQuoteWhenOnlyTheEndingBlockDiffers() {
        PassageAnnotationEntity single = PassageAnnotationEntity.quote(READER_ID,
                new Anchor(CHAPTER_ID, 1, BLADE, null, null), new Quotation(4, 5, "drew", null));
        when(quoteRepository.findSameRange(new QuoteRepository.QuotedRange(READER_ID, CHAPTER_ID, 1, 4, 5)))
                .thenReturn(List.of(single));
        CreateQuoteRequest twoBlocks = new CreateQuoteRequest(1, 4, 5, 2, "drew her blade.\n\nSteel", BLADE, null,
                STEEL, RANGE);

        assertThat(service.create(EMAIL, CHAPTER_ID, null, twoBlocks).created()).isTrue();
    }

    @Test
    void refusesASelectionWithoutTheHashOfItsFirstBlock() {
        CreateQuoteRequest unhashed = new CreateQuoteRequest(1, 4, 19, null, "drew her blade.", null, null, null,
                null);

        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, unhashed))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(quoteRepository, never()).save(any());
    }

    @Test
    void refusesASelectionOfBlanksOnlyOrOneThatRunsBackwards() {
        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, oneBlock("  ")))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.SELECTION_EMPTY));
        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null,
                new CreateQuoteRequest(1, 0, 1, 0, "She", BLADE, null, null, RANGE)))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER));
        verify(quoteRepository, never()).save(any());
    }

    @Test
    void refusesATextSentWithControlCharacters() {
        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, oneBlock("She\u0000")))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.QUOTE_TEXT_INVALID));
        verify(quoteRepository, never()).save(any());
    }

    @Test
    void givesTheAnchorOfTheQuoteAsStoredWithItsLocatorsForTheAppToPlace() {
        var chapter = locators.chapter(CHAPTER_ID, NOVEL_ID, 70L);
        PassageAnnotationEntity quote = PassageAnnotationEntity.quote(READER_ID,
                new Anchor(CHAPTER_ID, 1, BLADE, OPENING, STEEL), new Quotation(4, 5, "drew…", new QuoteSpan(2, RANGE)));
        when(annotations.findById(9L))
                .thenReturn(Optional.of(quote));

        var anchors = new QuoteAnchorService(cards, mock(PrintedPassageService.class), chapterCatalog, locators.service());
        QuoteAnchorResponse anchor = anchors.resolveAnchor(EMAIL, 9L);

        assertThat(anchor).isEqualTo(new QuoteAnchorResponse(true, 1, CHAPTER_ID, NOVEL_ID, BLADE, OPENING, STEEL, 2,
                RANGE, locators.editionOf(CHAPTER_ID), chapter));
    }

    @Test
    void answersMissingForTheQuoteOfAnotherReader() {
        var changes = new QuoteChangeService(quoteRepository, cards, mock(QuotePrintCleanupService.class),
                mock(ApplicationEventPublisher.class));
        var other = PassageAnnotationEntity.quote(READER_ID + 1, new Anchor(CHAPTER_ID, 1, BLADE, OPENING, STEEL),
                new Quotation(4, 5, "drew", null));
        when(annotations.findById(9L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> changes.delete(EMAIL, 9L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.QUOTE_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    /** A selection of the second block, from offset 4 to 19, with the anchor the app writes on it. */
    private static CreateQuoteRequest oneBlock(@Nullable String text) {
        return new CreateQuoteRequest(1, 4, 19, null, text, BLADE, OPENING, null, null);
    }
}
