package com.novelrealm.module.notification.bell;

import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.read.NotificationReadEvent;

/**
 * Lights the bell when a message is posted or reacted to; the phone announces new chapters itself. The listeners run
 * in the transaction of the fact, so that a message never exists without its notifications nor the reverse: an
 * {@code @ApplicationModuleListener}, which runs after the commit in a transaction of its own, would break that.
 * Nobody is notified of their own gesture. Each write takes the lock of the recipient's bell first (see
 * {@link NotificationRepository#lockBellOf}), so that the seqs of a bell commit in their order.
 */
@Component
class NotificationListener {

    private final NotificationRepository notificationRepository;
    private final ChapterLookupService chapterLookup;
    private final ApplicationEventPublisher events;

    NotificationListener(
            NotificationRepository notificationRepository,
            ChapterLookupService chapterLookup,
            ApplicationEventPublisher events) {
        this.notificationRepository = notificationRepository;
        this.chapterLookup = chapterLookup;
        this.events = events;
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        notificationRepository.lockBellOf(event.userId());
        notificationRepository.deleteBellOf(event.userId());
        NotificationReadEvent.signal(events, notificationRepository.findMembersToldOf(event.userId()));
    }

    @EventListener
    @Transactional
    void onMessageDeleted(MessageDeletedEvent event) {
        String kind = event.kind().name();
        List<Long> recipients = notificationRepository.findRecipientsOf(kind, event.messageId());

        if (recipients.isEmpty()) {
            return;
        }

        recipients.forEach(notificationRepository::lockBellOf);
        notificationRepository.deleteForComment(kind, event.messageId());
        NotificationReadEvent.signal(events, recipients);
    }

    @EventListener
    @Transactional
    void onVisibilityChanged(MessageDeletedEvent.VisibilityChanged event) {
        NotificationReadEvent.signal(events, notificationRepository.findRecipientsOf(event.kind().name(), event.messageId()));
    }

    @EventListener
    @Transactional
    void onEdit(MessagePostedEvent.Edited event) {
        var message = event.message();
        String kind = message.kind().name();

        notificationRepository.reviseExcerpt(kind, message.messageId(), NotificationEntity.excerptOf(message.body()));
        NotificationReadEvent.signal(events, notificationRepository.findRecipientsOf(kind, message.messageId()));
    }

    @EventListener
    @Transactional
    void onReply(ReplyPostedEvent event) {
        notifyOf(NotificationType.COMMENT_REPLY, event.recipientId(), event.message());
    }

    @EventListener
    @Transactional
    void onMention(MentionPostedEvent event) {
        notifyOf(NotificationType.MENTION, event.recipientId(), event.message());
    }

    /**
     * Groups the reactions on a message in one line while it is unread: a reaction joins it and brings it back to the
     * top; once it is read, the next reaction opens a new one. Either way the devices ring again. A reaction from a
     * member the author hides neither opens nor joins a group.
     */
    @EventListener
    @Transactional
    void onReaction(ReactionPostedEvent event) {
        MessagePostedEvent reactedTo = event.message();
        Long recipientId = reactedTo.authorId();

        if (!lockActiveBell(recipientId, event.reactorId(), reactedTo)) {
            return;
        }

        String kind = reactedTo.kind().name();
        Optional<Long> openGroup = notificationRepository.findOpenReactionGroup(recipientId, kind, reactedTo.messageId());
        openGroup.ifPresent(group -> notificationRepository.renewReactionGroup(group, event.reactorId()));
        Long groupId = openGroup.orElseGet(() -> notificationRepository.save(
                NotificationEntity.reaction(event.reactorId(), novelOf(reactedTo), reactedTo)).getId());

        notificationRepository.linkReactions(groupId, kind, reactedTo.messageId(), event.reactorId());
        events.publishEvent(new NotificationCreatedEvent(groupId, recipientId, NotificationType.REACTION));
    }

    /** The line counts one person less, and goes with the last of them. */
    @EventListener
    @Transactional
    void onReactionWithdrawn(ReactionPostedEvent.Withdrawn event) {
        MessagePostedEvent message = event.message();

        if (message.kind() == SourceKind.POST_COMMENT) {
            return;
        }

        String kind = message.kind().name();
        notificationRepository.lockBellOf(message.authorId());

        if (!notificationRepository.announcedReactions(kind, message.messageId())) {
            return;
        }

        notificationRepository.unlinkVoteAgainst(kind, message.messageId(), event.reactorId());
        notificationRepository.deleteEmptyReactionGroups(kind, message.messageId());
        NotificationReadEvent.signal(events, List.of(message.authorId()));
    }

    private void notifyOf(NotificationType type, Long recipientId, MessagePostedEvent message) {
        if (!lockActiveBell(recipientId, message.authorId(), message)) {
            return;
        }

        if (type == NotificationType.MENTION
                && notificationRepository.alreadyNotified(message.kind().name(), message.messageId(), recipientId)) {
            return;
        }

        Long novelId = novelOf(message);
        NotificationEntity notification =
                notificationRepository.save(new NotificationEntity(type, recipientId, novelId, message));

        events.publishEvent(new NotificationCreatedEvent(notification.getId(), recipientId, type));
    }

    /** Take the user's key before the bell, in deletion order. A late reply cannot recreate an erased inbox. */
    private boolean lockActiveBell(Long recipientId, Long actorId, MessagePostedEvent about) {
        if (about.kind() == SourceKind.POST_COMMENT || recipientId.equals(actorId) || !notificationRepository.lockActiveRecipient(recipientId)) {
            return false;
        }

        notificationRepository.lockBellOf(recipientId);

        return notificationRepository.announces(recipientId, actorId, about.kind().name(), about.messageId());
    }

    private Long novelOf(MessagePostedEvent message) {
        return chapterLookup.requireChapter(message.locationId()).novelId();
    }
}
