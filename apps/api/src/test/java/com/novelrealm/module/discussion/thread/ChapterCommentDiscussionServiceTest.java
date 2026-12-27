package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;

class ChapterCommentDiscussionServiceTest {

    private static final long AUTHOR_ID = 3L;
    private static final long MENTIONED_ID = 9L;
    private static final long CHAPTER_ID = 4L;
    private static final long MESSAGE_ID = 20L;

    private final MentionService mentions = mock(MentionService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CommentDiscussionService service =
            new CommentDiscussionService(mentions, reactions, votes, events);

    @Test
    void tellsTheMentionedUsersOfANewThreadOfTheirMention() {
        ChapterCommentEntity root = new ChapterCommentEntity(CHAPTER_ID, AUTHOR_ID, null, "Hi @friend");
        ReflectionTestUtils.setField(root, "id", MESSAGE_ID);
        MessagePostedEvent message =
                new MessagePostedEvent(
                        SourceKind.CHAPTER_COMMENT, MESSAGE_ID, AUTHOR_ID, CHAPTER_ID, null, "Hi @friend");
        List<MentionResponse> kept = List.of(new MentionResponse(MENTIONED_ID, "friend", "friend"));
        when(mentions.attach(message, List.of(MENTIONED_ID))).thenReturn(kept);

        assertThat(service.announce(MessagePostedEvent.chapter(root), null, List.of(MENTIONED_ID))).isEqualTo(kept);
        verify(events).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
    }

    @Test
    void tellsTheRepliedAuthorsThenTheMentionedInTheOrderOfTheirIds() {
        long threadAuthorId = 12L;
        long repliedAuthorId = 7L;
        ChapterCommentEntity root = withId(new ChapterCommentEntity(CHAPTER_ID, threadAuthorId, null, "Root"), 10L);
        ChapterCommentEntity answered = withId(new ChapterCommentEntity(CHAPTER_ID, repliedAuthorId, root, "Re"), 11L);
        ChapterCommentEntity saved = withId(new ChapterCommentEntity(CHAPTER_ID, AUTHOR_ID, root, "Hi"), MESSAGE_ID);
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, AUTHOR_ID, CHAPTER_ID, null, "Hi");
        when(mentions.attach(message, List.of(MENTIONED_ID, repliedAuthorId))).thenReturn(List.of(
                new MentionResponse(MENTIONED_ID, "friend", "friend"),
                new MentionResponse(repliedAuthorId, "replied", "replied")));

        service.announce(MessagePostedEvent.chapter(saved), answered, List.of(MENTIONED_ID, repliedAuthorId));

        InOrder inOrder = inOrder(events);
        inOrder.verify(events).publishEvent(new ReplyPostedEvent(repliedAuthorId, message));
        inOrder.verify(events).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
        inOrder.verify(events).publishEvent(new ReplyPostedEvent(threadAuthorId, message));
        verify(events, never()).publishEvent(new MentionPostedEvent(repliedAuthorId, message));
    }

    @Test
    void anEditAnnouncesNewMentionsInTheSameLockOrderAsAReply() {
        var message = new MessagePostedEvent(
                SourceKind.CHAPTER_COMMENT, MESSAGE_ID, AUTHOR_ID, CHAPTER_ID, null, "Hi @friend @reader");
        var selected = List.of(MENTIONED_ID, 7L);
        when(mentions.revise(message, selected)).thenReturn(selected);

        service.reviseMentions(message, selected);

        InOrder inOrder = inOrder(events);
        inOrder.verify(events).publishEvent(new MentionPostedEvent(7L, message));
        inOrder.verify(events).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
    }

    @Test
    void announcesNothingForAThreadWithoutMention() {
        ChapterCommentEntity root = withId(new ChapterCommentEntity(CHAPTER_ID, AUTHOR_ID, null, "Hi"), MESSAGE_ID);
        when(mentions.attach(any(), any())).thenReturn(List.of());

        assertThat(service.announce(MessagePostedEvent.chapter(root), null, null)).isEmpty();
        verifyNoInteractions(events);
    }

    @Test
    void forgetsTheMentionsReactionsAndVotesOfTheMessages() {
        List<Long> messageIds = List.of(10L, 11L);

        service.forget(SourceKind.CHAPTER_COMMENT, messageIds);

        verify(mentions).deleteFor(SourceKind.CHAPTER_COMMENT, messageIds);
        verify(reactions).deleteFor(SourceKind.CHAPTER_COMMENT, messageIds);
        verify(votes).deleteFor(SourceKind.CHAPTER_COMMENT, messageIds);
    }

    private static ChapterCommentEntity withId(ChapterCommentEntity comment, long id) {
        ReflectionTestUtils.setField(comment, "id", id);

        return comment;
    }
}
