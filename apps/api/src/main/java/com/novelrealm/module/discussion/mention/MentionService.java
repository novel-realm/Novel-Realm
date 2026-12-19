package com.novelrealm.module.discussion.mention;

import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

/** The {@code @pseudo} mentions of the discussion messages, resolved when a message is posted or edited. */
@Service
public class MentionService {

    /** Each mention notifies someone: past this, a message is a mailing list rather than a conversation. */
    static final int MAX_MENTIONS = 5;

    private final CommentMentionRepository mentionRepository;
    private final UserDirectoryService userDirectory;

    MentionService(CommentMentionRepository mentionRepository, UserDirectoryService userDirectory) {
        this.mentionRepository = mentionRepository;
        this.userDirectory = userDirectory;
    }

    /**
     * Records the mentions of a message just posted, in its transaction, and returns those kept: the users that exist,
     * other than the author, whose {@code @pseudo} appears in the body. The client resolves the ids; the server checks
     * them, so that a modified client cannot notify someone with nothing visible in the message.
     *
     * @throws ApiException when the message mentions more people than allowed
     */
    @Transactional
    public List<MentionResponse> attach(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        List<UserCardProjection> selected = resolve(message, mentionedUserIds);
        Set<String> written = writtenHandles(message.body(), List.of(), selected);

        return save(message, selected.stream().filter(card -> written.contains(card.pseudo())).toList());
    }

    /** Keep unchanged handles linked across renames and older clients. Return only newly mentioned people. */
    @Transactional
    public List<Long> revise(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        List<CommentMentionEntity> previous = mentionRepository.findBySourceKindAndSourceIdIn(
                message.kind(), List.of(message.messageId()));
        List<UserCardProjection> selected = resolve(message, mentionedUserIds);
        Set<String> written = writtenHandles(message.body(), previous, selected);
        Set<Long> retained = new HashSet<>();
        Set<String> handles = new HashSet<>();

        for (CommentMentionEntity mention : previous) {
            if (written.contains(mention.getHandle())) {
                retained.add(mention.getMentionedUserId());
                handles.add(mention.getHandle());
            } else {
                mentionRepository.delete(mention);
            }
        }

        List<UserCardProjection> added = selected.stream()
                .filter(card -> written.contains(card.pseudo()))
                .filter(card -> !retained.contains(card.id()) && !handles.contains(card.pseudo()))
                .toList();
        checkLimit(retained.size() + added.size());

        if (previous.size() > retained.size() && !added.isEmpty()) {
            // A renamed member can be picked again under their new name. Release their old unique key first.
            mentionRepository.flush();
        }

        Set<Long> original = previous.stream().map(CommentMentionEntity::getMentionedUserId).collect(Collectors.toSet());

        return save(message, added).stream().map(MentionResponse::userId).filter(id -> !original.contains(id)).toList();
    }

    private List<UserCardProjection> resolve(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        List<Long> candidates = candidatesOf(mentionedUserIds, message.authorId());

        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, UserCardProjection> cards = userDirectory.mentionCards(candidates, message.authorId(), true);

        return candidates.stream().map(cards::get).filter(Objects::nonNull).toList();
    }

    private List<MentionResponse> save(MessagePostedEvent message, List<UserCardProjection> written) {
        mentionRepository.saveAll(written.stream()
                .map(card -> new CommentMentionEntity(message.kind(), message.messageId(), card.id(), card.pseudo()))
                .toList());
        return written.stream()
                .map(card -> new MentionResponse(card.id(), card.pseudo(), card.pseudo()))
                .toList();
    }

    /** The mentions of these messages, by message id: a message without mention has no entry. */
    @Transactional(readOnly = true)
    public Map<Long, List<MentionResponse>> mentionsOf(
            SourceKind kind, Collection<Long> messageIds, @Nullable Long viewer) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }

        List<CommentMentionEntity> mentions = mentionRepository.findBySourceKindAndSourceIdIn(kind, messageIds);
        Set<Long> userIds = mentions.stream()
                .map(CommentMentionEntity::getMentionedUserId)
                .collect(Collectors.toSet());
        Map<Long, UserCardProjection> cards = userDirectory.mentionCards(userIds, viewer, false);

        return mentions.stream()
                .filter(mention -> cards.containsKey(mention.getMentionedUserId()))
                .collect(Collectors.groupingBy(
                        CommentMentionEntity::getSourceId,
                        Collectors.mapping(
                                mention -> new MentionResponse(
                                        mention.getMentionedUserId(),
                                        mention.getHandle(),
                                        Objects.requireNonNull(cards.get(mention.getMentionedUserId())).pseudo()),
                                Collectors.toList())));
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        mentionRepository.deleteMentionsOf(event.userId());
    }

    /** Deletes the mentions of messages being deleted: no foreign key ties them to the message. */
    @Transactional
    public void deleteFor(SourceKind kind, Collection<Long> messageIds) {
        if (!messageIds.isEmpty()) {
            mentionRepository.deleteBySourceKindAndSourceIdIn(kind, messageIds);
        }
    }

    private static List<Long> candidatesOf(@Nullable List<Long> mentionedUserIds, Long authorId) {
        if (mentionedUserIds == null) {
            return List.of();
        }

        List<Long> candidates = mentionedUserIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .filter(userId -> !userId.equals(authorId))
                .toList();
        checkLimit(candidates.size());

        return candidates;
    }

    private static void checkLimit(int count) {
        if (count > MAX_MENTIONS) {
            throw new ApiException(DiscussionErrorKind.TOO_MANY_MENTIONS, Map.of("max", MAX_MENTIONS));
        }
    }

    /** A longer pseudo can include a space or a dot. Only a separate occurrence can mention the shorter one too. */
    private static Set<String> writtenHandles(@Nullable String body, List<CommentMentionEntity> previous, List<UserCardProjection> selected) {
        if (body == null || !body.contains("@")) {
            return Set.of();
        }

        var handles = Stream.concat(previous.stream().map(CommentMentionEntity::getHandle), selected.stream().map(UserCardProjection::pseudo))
                .distinct().sorted(Comparator.comparingInt(String::length).reversed()).toList();
        var occupied = new BitSet(body.length());
        Set<String> written = new HashSet<>();

        for (String handle : handles) {
            var matches = Pattern.compile("(?<![\\p{L}\\p{N}_])@" + Pattern.quote(handle)
                    + "(?![\\p{L}\\p{N}_'’-])").matcher(body);

            while (matches.find()) {
                int next = occupied.nextSetBit(matches.start());

                if (next < 0 || next >= matches.end()) {
                    occupied.set(matches.start(), matches.end());
                    written.add(handle);
                }
            }
        }

        return written;
    }
}
