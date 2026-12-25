package com.novelrealm.module.moderation.notice;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.novelrealm.platform.mail.MailService;

/** The mail that tells a member what the team decided, around the words of the moderator. */
@Service
class ModerationMailService {

    /** The team writes to every member in one language, whatever the one of their account. */
    private static final Locale LANGUAGE = Locale.ENGLISH;

    private static final ResourceBundle.Control MAIL_BUNDLES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private static final String TEMPLATE = """
            <div style="font-family: Arial, sans-serif; font-size: 16px; line-height: 1.5;">
              <p>%s</p>
              <p>%s</p>
              <p>%s</p>
            </div>
            """;

    private final MailService mailService;

    ModerationMailService(MailService mailService) {
        this.mailService = mailService;
    }

    /**
     * The pseudo and the message are escaped: neither may bring its own markup into a mail of the project.
     *
     * @throws org.springframework.mail.MailException when the mail cannot be built or sent
     */
    void send(ModerationNoticeProjection notice) {
        ResourceBundle mail = ResourceBundle.getBundle("i18n.mail", LANGUAGE, MAIL_BUNDLES);
        String greeting = new MessageFormat(mail.getString("moderation.greeting"), LANGUAGE).format(new Object[]{notice.pseudo()});
        String message = HtmlUtils.htmlEscape(notice.message()).replace("\n", "<br>");
        String html = TEMPLATE.formatted(HtmlUtils.htmlEscape(greeting), message, mail.getString("moderation.signature"));

        mailService.sendHtml(notice.email(), mail.getString("moderation.subject"), html);
    }
}
