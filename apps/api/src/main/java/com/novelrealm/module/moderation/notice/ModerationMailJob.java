package com.novelrealm.module.moderation.notice;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends what the moderators wrote to the members. A server without a mail account sends nothing. */
@Component
class ModerationMailJob {

    private static final Logger log = LoggerFactory.getLogger(ModerationMailJob.class);

    private final ModerationNoticeRepository notices;
    private final ModerationMailService mails;
    private final boolean withMail;

    ModerationMailJob(ModerationNoticeRepository notices, ModerationMailService mails,
            @Value("${spring.mail.username:}") String account) {
        this.notices = notices;
        this.mails = mails;
        this.withMail = !account.isBlank();
    }

    /** One at a time, each in its own transaction: a server that stops loses at most the mail it was sending. */
    @Scheduled(fixedDelayString = "PT1M")
    void sendDue() {
        if (!withMail) {
            return;
        }

        Optional<ModerationNoticeProjection> notice = notices.claimAfter(0);

        while (notice.isPresent()) {
            long id = notice.get().id();
            send(notice.get());
            notice = notices.claimAfter(id);
        }
    }

    /** The refusal of a mail server may quote the address, so the log names its type alone. */
    private void send(ModerationNoticeProjection notice) {
        try {
            mails.send(notice);
        } catch (MailException failure) {
            notices.release(notice.id());
            log.warn("The mail of the moderation action {} did not leave: {}", notice.id(), failure.getClass().getSimpleName());
        }
    }
}
