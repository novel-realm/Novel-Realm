package com.novelrealm.module.messaging.candidate;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.conversation.ConversationService.MessagingReach;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;

/** {@code commonNovels} is read for one member at a time: a page of candidates leaves it null. */
public record MessagingCandidateResponse(DirectMemberResponse member, @Nullable String bio, boolean followsYou,
        boolean following, MessagingReach reach, @Nullable Long conversationId, @Nullable CommonNovelsResponse commonNovels) {

    MessagingCandidateResponse withCommonNovels(CommonNovelsResponse common) {
        return new MessagingCandidateResponse(member, bio, followsYou, following, reach, conversationId, common);
    }
}
