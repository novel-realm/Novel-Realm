package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;

class PassageCommentDiscussionServiceTest {

    private static final long AUTHOR_ID = 3L;
    private static final long THREAD_AUTHOR_ID = 8L;
    private static final long MENTIONED_ID = 9L;
    private static final long CHAPTER_ID = 4L;
    private static final Anchor ANCHOR = new Anchor(CHAPTER_ID, 0, "hash", null, null);
    private static final List<Long> MENTIONED = List.of(THREAD_AUTHOR_ID, MENTIONED_ID);

    private final MentionService mentions = mock(MentionService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CommentDiscussionService service =
            new CommentDiscussionService(mentions, reactions, votes, events);

    @Test
    void tellsTheThreadAuthorOfTheReplyAndTheOtherMentionedUsersOfTheirMention() {
        PassageAnnotationEntity root = comment(10L, THREAD_AUTHOR_ID, null);
        PassageAnnotationEntity reply = comment(20L, AUTHOR_ID, root);
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, 20L, AUTHOR_ID, CHAPTER_ID, 1, "Hi");
        when(mentions.attach(message, MENTIONED)).thenReturn(List.of(
                new MentionResponse(THREAD_AUTHOR_ID, "author", "author"),
                new MentionResponse(MENTIONED_ID, "friend", "friend")));

        List<MentionResponse> kept = service.announce(
                MessagePostedEvent.passage(reply, 1), root, MENTIONED);

        assertThat(kept).extracting(MentionResponse::userId).containsExactly(THREAD_AUTHOR_ID, MENTIONED_ID);
        verify(events).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
        verify(events).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(new MentionPostedEvent(THREAD_AUTHOR_ID, message));
    }

    @Test
    void tellsTheThreadAuthorAndTheAuthorOfTheReplyAnsweredOnceEach() {
        PassageAnnotationEntity root = comment(10L, THREAD_AUTHOR_ID, null);
        PassageAnnotationEntity answered = comment(11L, MENTIONED_ID, root);
        PassageAnnotationEntity reply = comment(20L, AUTHOR_ID, root);
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, 20L, AUTHOR_ID, CHAPTER_ID, 1, "Hi");
        when(mentions.attach(message, MENTIONED)).thenReturn(List.of(
                new MentionResponse(THREAD_AUTHOR_ID, "author", "author"),
                new MentionResponse(MENTIONED_ID, "friend", "friend")));

        service.announce(MessagePostedEvent.passage(reply, 1), answered, MENTIONED);

        InOrder inOrder = inOrder(events);
        inOrder.verify(events).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
        inOrder.verify(events).publishEvent(new ReplyPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(any(MentionPostedEvent.class));
    }

    @Test
    void theSameReaderGetsOneReplyForTheirRootTheirAnswerAndTheirMention() {
        PassageAnnotationEntity root = comment(10L, THREAD_AUTHOR_ID, null);
        PassageAnnotationEntity answered = comment(11L, THREAD_AUTHOR_ID, root);
        var message = MessagePostedEvent.passage(comment(20L, AUTHOR_ID, root), 1);
        var selected = List.of(THREAD_AUTHOR_ID);
        when(mentions.attach(message, selected)).thenReturn(List.of(
                new MentionResponse(THREAD_AUTHOR_ID, "author", "author")));

        service.announce(message, answered, selected);

        verify(events).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
        verify(events, never()).publishEvent(any(MentionPostedEvent.class));
    }

    @Test
    void answersALiveReplyWithoutNotifyingTheAuthorWhoRemovedTheRoot() {
        PassageAnnotationEntity root = comment(10L, THREAD_AUTHOR_ID, null);
        PassageAnnotationEntity answered = comment(11L, MENTIONED_ID, root);
        root.softDelete();
        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, 20L, AUTHOR_ID, CHAPTER_ID, 1, "Hi");

        service.announce(MessagePostedEvent.passage(comment(20L, AUTHOR_ID, root), 1), answered, List.of());

        verify(events).publishEvent(new ReplyPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
    }

    @Test
    void sendsNoReplyForACommentThatOpensAThread() {
        PassageAnnotationEntity root = comment(20L, AUTHOR_ID, null);
        when(mentions.attach(any(), any())).thenReturn(List.of());

        service.announce(MessagePostedEvent.passage(root, 0), null, List.of());

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void forgetsTheMentionsReactionsAndVotesOfTheComments() {
        List<Long> ids = List.of(10L, 11L);

        service.forget(SourceKind.PASSAGE_COMMENT, ids);

        verify(mentions).deleteFor(SourceKind.PASSAGE_COMMENT, ids);
        verify(reactions).deleteFor(SourceKind.PASSAGE_COMMENT, ids);
        verify(votes).deleteFor(SourceKind.PASSAGE_COMMENT, ids);
    }

    private static PassageAnnotationEntity comment(long id, long userId, @Nullable PassageAnnotationEntity parent) {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(userId, ANCHOR, parent, "Hi");
        ReflectionTestUtils.setField(comment, "id", id);

        return comment;
    }
}
