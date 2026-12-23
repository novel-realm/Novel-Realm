package com.novelrealm.module.messaging.moderation;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.sending.MessageWriterService;

@Service
class MessageReportService {

    private final CommunityReportService reports;
    private final MessagingAccessService access;
    private final MessageWriterService messages;

    MessageReportService(
            CommunityReportService reports, MessagingAccessService access, MessageWriterService messages) {
        this.reports = reports;
        this.access = access;
        this.messages = messages;
    }

    @Transactional
    void report(long viewer, long conversation, @Nullable Long message, SocialReportRequest request) {
        var context = access.lock(viewer, conversation);

        if (context.firstSender() == null || (message != null && messages.requireMessage(viewer, conversation, message).senderId() == viewer)) {
            throw MessagingAccessService.invalid(MessagingErrorKind.REPORT_TARGET_REQUIRED);
        }

        SocialReportRequest report = typed(request);

        if (message == null) {
            reports.submit(viewer, context.peer(), Target.CONVERSATION, conversation, null, report.code(), report.words());
        } else {
            reports.submit(viewer, context.peer(), Target.MESSAGE, message, conversation, report.code(), report.words());
        }
    }

    /** The app up to 1.11.0 sends the code of the reason it offers as the words of the report. */
    private static SocialReportRequest typed(SocialReportRequest request) {
        if (request.reasonCode() != null) {
            return request;
        }

        String words = request.words();

        return switch (words) {
            case "HARASSMENT", "INAPPROPRIATE", "SPAM", "OTHER" -> new SocialReportRequest(ReportReason.valueOf(words), null);
            case null, default -> request;
        };
    }
}
