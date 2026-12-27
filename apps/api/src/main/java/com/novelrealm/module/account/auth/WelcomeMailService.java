package com.novelrealm.module.account.auth;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.novelrealm.platform.mail.MailService;

/** The mail that welcomes a new account and links to the sign-in page of the web client. */
@Service
class WelcomeMailService {

    private static final ResourceBundle.Control MAIL_BUNDLES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private static final String TEMPLATE = """
            <div style="font-family: Arial, sans-serif; background-color: #0b0e11; padding: 40px; color: #eaecef;">
              <div style="max-width: 480px; margin: 0 auto; background-color: #1e2329; border-radius: 12px; padding: 32px;">
                <h1 style="font-size: 24px; margin: 0 0 8px;">
                  Novel<span style="color: #fcd535;">Realm</span>
                </h1>
                <h2 style="font-size: 18px; font-weight: 600; margin: 24px 0 12px;">
                  %s
                </h2>
                <p style="color: #929aa5; line-height: 1.6; margin: 0 0 24px;">
                  %s
                </p>
                <a href="%s/login"
                   style="display: inline-block; background-color: #fcd535; color: #181a20;
                          text-decoration: none; font-weight: 600; padding: 12px 24px;
                          border-radius: 8px;">
                  %s
                </a>
              </div>
            </div>
            """;

    private final MailService mailService;
    private final String frontendUrl;

    WelcomeMailService(MailService mailService, @Value("${app.frontend-url}") String frontendUrl) {
        this.mailService = mailService;
        this.frontendUrl = frontendUrl;
    }

    /**
     * The pseudo is the member's own text, and is escaped: in the HTML of the mail, a
     * markup pseudo would put its links and images under the sender of the project.
     *
     * @throws org.springframework.mail.MailException when the message cannot be built or sent
     */
    void send(String toAddress, String pseudo, @Nullable String language) {
        Locale locale = language == null ? Locale.FRENCH : Locale.forLanguageTag(language);
        ResourceBundle mail = ResourceBundle.getBundle("i18n.mail", locale, MAIL_BUNDLES);
        String greeting = new MessageFormat(mail.getString("welcome.greeting"), locale).format(new Object[]{pseudo});
        String html = TEMPLATE.formatted(HtmlUtils.htmlEscape(greeting), mail.getString("welcome.body"),
                frontendUrl, mail.getString("welcome.action"));

        mailService.sendHtml(toAddress, mail.getString("welcome.subject"), html);
    }
}
