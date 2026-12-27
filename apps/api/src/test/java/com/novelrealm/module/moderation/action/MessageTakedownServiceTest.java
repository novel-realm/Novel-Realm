package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.discussion.takedown.ChapterCommentTakedownService;
import com.novelrealm.module.messaging.takedown.DirectMessageTakedownService;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.module.passage.takedown.PassageCommentTakedownService;
import com.novelrealm.module.review.ReviewTakedownService;
import com.novelrealm.module.social.takedown.PostTakedownService;
import com.novelrealm.module.social.takedown.ReplyTakedownService;
import com.novelrealm.platform.web.ApiException;

class MessageTakedownServiceTest {

    @ParameterizedTest
    @EnumSource(value = Target.class, names = {"MEMBER", "CONVERSATION", "POST", "MESSAGE"})
    void onlyCommentsRepliesAndReviewsAcceptModeratorSpoilerMarks(Target target) {
        var messages = new MessageTakedownService(mock(JdbcClient.class), mock(ChapterCommentTakedownService.class),
                mock(PassageCommentTakedownService.class), mock(ReviewTakedownService.class), mock(PostTakedownService.class),
                mock(ReplyTakedownService.class), mock(DirectMessageTakedownService.class));

        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> messages.markSpoiler(target, 1L, true))
                .extracting(ApiException::code).isEqualTo(ModerationErrorKind.MOVE_NOT_ALLOWED);
    }
}
