package com.novelrealm.module.messaging.sending;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.composition.DirectMessageRequest;
import com.novelrealm.module.messaging.composition.MessageContentValidator;
import com.novelrealm.module.messaging.conversation.ConversationService;
import com.novelrealm.module.messaging.history.DirectMessageQueryService;
import com.novelrealm.module.messaging.history.DirectMessageResponse;
import com.novelrealm.module.messaging.share.MessageShareService;

@Service
public class DirectMessageService {

    private final MessagingAccessService access;
    private final ConversationService conversations;
    private final MessageShareService shares;
    private final MessageWriterService writer;
    private final DirectMessageQueryService messages;

    DirectMessageService(MessagingAccessService access, ConversationService conversations, MessageShareService shares,
            MessageWriterService writer, DirectMessageQueryService messages) {
        this.access = access;
        this.conversations = conversations;
        this.shares = shares;
        this.writer = writer;
        this.messages = messages;
    }

    @Transactional
    public DirectMessageResponse send(long viewer, long conversation, DirectMessageRequest request) {
        var context = access.lock(viewer, conversation);
        var content = MessageContentValidator.from(request);
        long id = writer.prior(viewer, request.clientId(), content.fingerprint(conversation)).orElseGet(() -> {
            conversations.startOrContinue(context);
            var share = content.quoteMessageId() == null ? shares.capture(viewer, content)
                    : messages.card(viewer, content.quoteMessageId());

            return writer.send(context, request.clientId(), content, share);
        });

        return messages.one(viewer, conversation, id, false);
    }
}
