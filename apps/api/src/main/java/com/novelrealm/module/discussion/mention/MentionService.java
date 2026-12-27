package com.novelrealm.module.discussion.mention;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
import com.novelrealm.module.discussion.message.MentionValidator;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

/** Resolves {@code @pseudo} links when a comment or post is written or edited. */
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
        return apply(new Source(message), mentionedUserIds, true).linked();
    }

    /** Keep unchanged handles linked across renames and older clients. Return only newly mentioned people. */
    @Transactional
    public List<Long> revise(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        return apply(new Source(message), mentionedUserIds, false).added();
    }

    /** A post is a mention source only. It never enters a chapter stream or a comment notification. */
    @Transactional
    public Revision revisePost(long post, long author, @Nullable String text, @Nullable List<Long> mentionedUserIds) {
        Revision result = apply(new Source(MentionKind.POST, post, author, text), mentionedUserIds, false);

        // The feed reads through JDBC in this transaction, before Hibernate would flush pending removals.
        if (!result.removed().isEmpty()) mentionRepository.flush();

        return result;
    }

    private Revision apply(Source message, @Nullable List<Long> mentionedUserIds, boolean creating) {
        List<CommentMentionEntity> previous = creating ? List.of()
                : mentionRepository.findBySourceKindAndSourceIdInOrderById(message.kind(), List.of(message.messageId()));
        List<UserCardProjection> selected = resolve(message, mentionedUserIds);
        Set<String> written = MentionValidator.written(message.body(), Stream.concat(
                previous.stream().map(CommentMentionEntity::getHandle), selected.stream().map(UserCardProjection::pseudo)).toList());
        Set<Long> retained = new HashSet<>();
        Set<Long> removed = new HashSet<>();
        Set<String> handles = new HashSet<>();

        for (CommentMentionEntity mention : previous) {
            if (written.contains(mention.getHandle())) {
                retained.add(mention.getMentionedUserId());
                handles.add(mention.getHandle());
            } else {
                removed.add(mention.getMentionedUserId());
                mentionRepository.delete(mention);
            }
        }

        List<UserCardProjection> added = selected.stream()
                .filter(card -> written.contains(card.pseudo()))
                .filter(card -> !retained.contains(card.id()) && !handles.contains(card.pseudo()))
                .toList();
        checkLimit(retained.size() + added.size());

        if (!removed.isEmpty() && !added.isEmpty()) {
            // A renamed member can be picked again under their new name. Release their old unique key first.
            mentionRepository.flush();
        }

        List<MentionResponse> linked = save(message, added);
        List<Long> notify = linked.stream().map(MentionResponse::userId).filter(id -> !removed.contains(id)).toList();
        linked.forEach(mention -> removed.remove(mention.userId()));

        return new Revision(linked, notify, Set.copyOf(removed));
    }

    private List<UserCardProjection> resolve(Source message, @Nullable List<Long> mentionedUserIds) {
        if (mentionedUserIds == null) {
            return List.of();
        }

        var candidates = mentionedUserIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .filter(userId -> !userId.equals(message.authorId()))
                .toList();
        checkLimit(candidates.size());

        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, UserCardProjection> cards = userDirectory.mentionCards(candidates, message.authorId(), true);

        if (message.kind() == MentionKind.POST_COMMENT) {
            var readers = mentionRepository.readersOfPostComment(candidates, message.messageId());
            candidates = candidates.stream().filter(readers::contains).toList();
        }

        return candidates.stream().map(cards::get).filter(Objects::nonNull).toList();
    }

    private List<MentionResponse> save(Source message, List<UserCardProjection> written) {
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

        var mentions = mentionRepository.findBySourceKindAndSourceIdInOrderById(MentionKind.from(kind), messageIds);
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
            mentionRepository.deleteBySourceKindAndSourceIdIn(MentionKind.from(kind), messageIds);
        }
    }

    private record Source(MentionKind kind, Long messageId, Long authorId, @Nullable String body) {

        Source(MessagePostedEvent event) {
            this(MentionKind.from(event.kind()), event.messageId(), event.authorId(), event.body());
        }
    }

    public record Revision(List<MentionResponse> linked, List<Long> added, Set<Long> removed) {}

    private static void checkLimit(int count) {
        if (count > MAX_MENTIONS) {
            throw new ApiException(DiscussionErrorKind.TOO_MANY_MENTIONS, Map.of("max", MAX_MENTIONS));
        }
    }
}
