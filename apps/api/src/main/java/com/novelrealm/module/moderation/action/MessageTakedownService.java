package com.novelrealm.module.moderation.action;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.discussion.takedown.ChapterCommentTakedownService;
import com.novelrealm.module.messaging.takedown.DirectMessageTakedownService;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.module.passage.takedown.PassageCommentTakedownService;
import com.novelrealm.module.review.ReviewTakedownService;
import com.novelrealm.module.social.takedown.PostAnchorProjection;
import com.novelrealm.module.social.takedown.PostTakedownService;
import com.novelrealm.module.social.takedown.ReplyTakedownService;
import com.novelrealm.platform.web.ApiException;

/** Reaches the module that owns a message, whatever its kind. */
@Service
@Transactional
public class MessageTakedownService {

    private final JdbcClient jdbc;
    private final ChapterCommentTakedownService chapterComments;
    private final PassageCommentTakedownService passageComments;
    private final ReviewTakedownService reviews;
    private final PostTakedownService posts;
    private final ReplyTakedownService replies;
    private final DirectMessageTakedownService messages;

    MessageTakedownService(JdbcClient jdbc, ChapterCommentTakedownService chapterComments,
            PassageCommentTakedownService passageComments, ReviewTakedownService reviews, PostTakedownService posts,
            ReplyTakedownService replies, DirectMessageTakedownService messages) {
        this.jdbc = jdbc;
        this.chapterComments = chapterComments;
        this.passageComments = passageComments;
        this.reviews = reviews;
        this.posts = posts;
        this.replies = replies;
        this.messages = messages;
    }

    /** Who wrote a message others can read, empty for anything else. */
    @Transactional(readOnly = true)
    public Optional<Long> authorOf(Target kind, long id) {
        return switch (kind) {
            case CHAPTER_COMMENT -> author("SELECT user_id FROM chapter_comment WHERE id = ?", id);
            case PASSAGE_COMMENT ->
                author("SELECT user_id FROM passage_annotation WHERE id = ? AND kind = 'COMMENT' AND NOT is_private", id);
            case REVIEW -> author("SELECT user_id FROM review WHERE id = ?", id);
            case POST -> author("SELECT author_id FROM social_post WHERE id = ?", id);
            case REPLY -> author("SELECT author_id FROM social_reply WHERE id = ?", id);
            case MESSAGE -> author("SELECT sender_id FROM dm_message WHERE id = ?", id);
            case MEMBER, CONVERSATION -> throw notAllowed();
        };
    }

    /** Whether the message was shown and is now hidden. */
    public boolean hide(Target kind, long id) {
        return switch (kind) {
            case CHAPTER_COMMENT -> chapterComments.hide(id);
            case PASSAGE_COMMENT -> passageComments.hide(id);
            case REVIEW -> reviews.hide(id);
            case POST -> posts.hide(id);
            case REPLY -> replies.hide(id);
            case MESSAGE -> messages.hide(id);
            case MEMBER, CONVERSATION -> throw notAllowed();
        };
    }

    void restore(Target kind, long id) {
        switch (kind) {
            case CHAPTER_COMMENT -> chapterComments.restore(id);
            case PASSAGE_COMMENT -> passageComments.restore(id);
            case REVIEW -> reviews.restore(id);
            case POST -> posts.restore(id);
            case REPLY -> replies.restore(id);
            case MESSAGE -> messages.restore(id);
            case MEMBER, CONVERSATION -> throw notAllowed();
        }
    }

    /** Undo only changes the team's mark. */
    public boolean markSpoiler(Target kind, long id, boolean spoiler) {
        return switch (kind) {
            case CHAPTER_COMMENT -> chapterComments.markSpoiler(id, spoiler);
            case REPLY -> replies.markSpoiler(id, spoiler);
            case PASSAGE_COMMENT -> passageComments.markSpoiler(id, spoiler);
            case REVIEW -> reviews.markSpoiler(id, spoiler);
            case MEMBER, CONVERSATION, POST, MESSAGE -> throw notAllowed();
        };
    }

    /** Keeps a post for those who read a chapter of its novel, and gives its former anchor. */
    public PostAnchorProjection anchor(long post, long chapterNumber) {
        return posts.anchor(post, chapterNumber);
    }

    void restoreAnchor(long post, PostAnchorProjection former) {
        posts.restoreAnchor(post, former);
    }

    private Optional<Long> author(String query, long id) {
        return jdbc.sql(query).param(id).query(Long.class).optional();
    }

    private static ApiException notAllowed() {
        return new ApiException(ModerationErrorKind.MOVE_NOT_ALLOWED);
    }
}
