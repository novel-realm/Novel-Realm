package com.novelrealm.module.passage.activity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.EmojiValidator;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.passage.annotation.PassageAnchorService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.CommentTallyProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository.ReactionTallyProjection;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.platform.web.ApiException;

/**
 * The marks in the margin of the reader: the comments and reactions of every block of a chapter, counted in one call
 * when the chapter opens, and the reactions a reader toggles on a block. The server holds no text of the chapter, so
 * an anchor counts at the index it was written at; the same counts also go out one per anchor, for the app to place
 * on its own blocks. The comments and reactions of the members hidden from the reader are not counted,
 * nor are the comments the reader reported.
 */
@Service
class PassageActivityService {

    /** The defaults of the quick reaction bar, for a reader who has not reacted yet; the full picker offers the rest. */
    static final List<String> QUICK_EMOJIS = List.of("❤️", "😂", "🤯", "😭", "🔥", "😱");

    private final PassageAnnotationRepository annotationRepository;
    private final PassageAnchorService anchorService;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;

    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;

    PassageActivityService(CommunityPolicyService policy,
            PassageAnnotationRepository annotationRepository,
            PassageAnchorService anchorService,
            UserDirectoryService userDirectory,
            CommunityReportService reports,
            ApplicationEventPublisher events) {
        this.policy = policy;
        this.annotationRepository = annotationRepository;
        this.anchorService = anchorService;
        this.userDirectory = userDirectory;
        this.reports = reports;
        this.events = events;
    }

    @Transactional(readOnly = true)
    ChapterActivityResponse activity(String email, Long chapterId) {
        Long userId = userDirectory.requireIdByEmail(email);
        anchorService.requireChapter(chapterId);
        Collection<Long> hidden = userDirectory.hiddenFrom(userId).asParameter();

        List<CommentTallyProjection> comments = annotationRepository.tallyComments(chapterId, hidden,
                reports.reportedBy(userId, Target.PASSAGE_COMMENT));
        List<ReactionTallyProjection> reactions = annotationRepository.tallyReactions(chapterId, userId, hidden);

        Map<Integer, BlockActivity> activityByBlock = new TreeMap<>();
        comments.forEach(tally -> activityByBlock.computeIfAbsent(tally.getBlockIndex(), index -> new BlockActivity())
                .addComments(tally.getTotal()));
        reactions.forEach(tally -> activityByBlock.computeIfAbsent(tally.getBlockIndex(), index -> new BlockActivity())
                .addReaction(tally.getEmoji(), tally.getTotal(), tally.getMine() > 0));

        return new ChapterActivityResponse(
                activityByBlock.entrySet().stream()
                        .map(block -> block.getValue().toResponse(block.getKey()))
                        .toList(),
                0,
                activityByPassage(comments, reactions));
    }

    /**
     * Puts the emoji on the block, or removes it when the reader had put it; a reader may put several emojis on a
     * block. A request that says the state it wants, and finds it, changes nothing. The app removes a reaction by the
     * anchor it was stored with, which may name a former text of the block. The toggles of one reader run one after the
     * other: two taps at once would both find nothing to remove, and both store the emoji.
     *
     * @throws ApiException when the app sent no hash of the block, or the string is not an emoji
     */
    @Transactional
    PassageReactionResponse react(String email, Long chapterId, ReactToPassageRequest request) {
        Long userId = userDirectory.requireIdByEmail(email);
        Anchor anchor = anchorService.requireAnchor(chapterId, request.anchor());
        String emoji = EmojiValidator.sanitize(request.emoji())
                .orElseThrow(() -> new ApiException(DiscussionErrorKind.INVALID_EMOJI));

        userDirectory.lockWriter(userId);

        List<PassageAnnotationEntity> onThisBlock = annotationRepository.findReactions(anchor, userId).stream()
                .filter(reaction -> emoji.equals(qualified(reaction.getEmoji())))
                .filter(reaction -> reaction.anchor().equals(anchor))
                .toList();
        Boolean wanted = request.active();

        if (wanted != null && wanted != onThisBlock.isEmpty()) {
            return reactionsOf(anchor, userId);
        }

        if (onThisBlock.isEmpty()) {
            policy.record(userId, CommunityPolicyService.Action.REACTION);
            annotationRepository.save(PassageAnnotationEntity.reaction(userId, anchor, emoji));
        } else {
            policy.recordWithdrawal(userId, CommunityPolicyService.Action.REACTION);
            annotationRepository.deleteAll(onThisBlock);
        }

        // Counted again from the database, or the chip would jump back under the finger.
        annotationRepository.flush();
        events.publishEvent(new DiscussionChangedEvent(chapterId, SourceKind.PASSAGE_COMMENT));

        return reactionsOf(anchor, userId);
    }

    /**
     * The emoji of a stored reaction as the validator qualifies it today. Rows stored before may hold {@code ❤} for
     * {@code ❤️}: they count as the same reaction, and the reader's toggle removes them. A stored string the validator
     * no longer accepts stays as it is.
     */
    private static @Nullable String qualified(@Nullable String stored) {
        return stored == null ? null : EmojiValidator.sanitize(stored).orElse(stored);
    }

    /** The counts of each anchor as written, in the order of the blocks, for the app to place. */
    private static List<PassageActivityResponse> activityByPassage(
            List<CommentTallyProjection> comments, List<ReactionTallyProjection> reactions) {
        Map<StoredPassage, BlockActivity> activityByPassage = new TreeMap<>(StoredPassage.IN_READING_ORDER);

        comments.forEach(tally -> activityByPassage.computeIfAbsent(StoredPassage.of(tally), key -> new BlockActivity())
                .addComments(tally.getTotal()));
        reactions.forEach(tally -> activityByPassage.computeIfAbsent(StoredPassage.of(tally), key -> new BlockActivity())
                .addReaction(tally.getEmoji(), tally.getTotal(), tally.getMine() > 0));

        return activityByPassage.entrySet().stream()
                .map(passage -> passage.getValue().toPassageResponse(passage.getKey()))
                .toList();
    }

    private PassageReactionResponse reactionsOf(Anchor anchor, Long userId) {
        BlockActivity activity = new BlockActivity();
        Collection<Long> hidden = userDirectory.hiddenFrom(userId).asParameter();

        annotationRepository.tallyReactions(anchor.chapterId(), userId, hidden).stream()
                .filter(tally -> anchor.equals(new Anchor(anchor.chapterId(), tally.getBlockIndex(),
                        tally.getTextHash(), tally.getPrevHash(), tally.getNextHash())))
                .forEach(tally -> activity.addReaction(tally.getEmoji(), tally.getTotal(), tally.getMine() > 0));
        return activity.toReactionResponse(anchor);
    }

    /** An anchor as stored: the block index when written, the hash of the block and those of its neighbours. */
    private record StoredPassage(int blockIndex, String textHash, @Nullable String prevHash, @Nullable String nextHash) {

        static final Comparator<StoredPassage> IN_READING_ORDER = Comparator.comparingInt(StoredPassage::blockIndex)
                .thenComparing(StoredPassage::textHash)
                .thenComparing(StoredPassage::prevHash, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(StoredPassage::nextHash, Comparator.nullsFirst(Comparator.naturalOrder()));

        static StoredPassage of(CommentTallyProjection tally) {
            return new StoredPassage(tally.getBlockIndex(), tally.getTextHash(), tally.getPrevHash(), tally.getNextHash());
        }

        static StoredPassage of(ReactionTallyProjection tally) {
            return new StoredPassage(tally.getBlockIndex(), tally.getTextHash(), tally.getPrevHash(), tally.getNextHash());
        }
    }

    /**
     * The activity of one block while the rows of a chapter add up. Emojis come from the full keyboard, so they sort
     * by count, most first, then by the emoji itself: the order stays the same from one call to the next.
     */
    private static final class BlockActivity {

        private static final Comparator<Map.Entry<String, Long>> MOST_USED_FIRST =
                Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey());

        private long comments;
        private final Map<String, Long> countsByEmoji = new LinkedHashMap<>();
        private final List<String> myReactions = new ArrayList<>();

        void addComments(long count) {
            comments += count;
        }

        void addReaction(String storedEmoji, long count, boolean mine) {
            String emoji = qualified(storedEmoji);

            if (emoji == null) {
                return;
            }

            countsByEmoji.merge(emoji, count, Long::sum);

            // Two rows of the reader may land here: two anchors written at this index on different texts, or two forms
            // of one emoji stored before the emojis were qualified.
            if (mine && !myReactions.contains(emoji)) {
                myReactions.add(emoji);
            }
        }

        BlockActivityResponse toResponse(int blockIndex) {
            return new BlockActivityResponse(blockIndex, comments, tallies(), List.copyOf(myReactions));
        }

        PassageReactionResponse toReactionResponse(Anchor anchor) {
            return new PassageReactionResponse(anchor.blockIndex(), List.copyOf(myReactions), tallies(),
                    anchor.textHash(), anchor.prevHash(), anchor.nextHash());
        }

        PassageActivityResponse toPassageResponse(StoredPassage passage) {
            return new PassageActivityResponse(passage.blockIndex(), passage.textHash(), passage.prevHash(),
                    passage.nextHash(), comments, tallies(), List.copyOf(myReactions));
        }

        private List<EmojiTallyResponse> tallies() {
            return countsByEmoji.entrySet().stream()
                    .sorted(MOST_USED_FIRST)
                    .map(entry -> new EmojiTallyResponse(entry.getKey(), entry.getValue()))
                    .toList();
        }
    }
}
