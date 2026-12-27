package com.novelrealm.module.account.auth;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.Executor;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.novelrealm.platform.mail.MailService;

/** The mail that welcomes a new account and links to the sign-in page of the web client. */
@Service
class WelcomeMailService {

    private static final Logger log = LoggerFactory.getLogger(WelcomeMailService.class);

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
    private final Executor executor;
    private final String frontendUrl;

    WelcomeMailService(MailService mailService, @Qualifier(WelcomeMailConfig.EXECUTOR) Executor executor,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.mailService = mailService;
        this.executor = executor;
        this.frontendUrl = frontendUrl;
    }

    /** Sends the mail in the background: a slow mail server does not hold the registration, and a failed mail is lost. */
    void send(String toAddress, String pseudo, @Nullable String language) {
        executor.execute(() -> {
            try {
                deliver(toAddress, pseudo, language);
            } catch (MailException exception) {
                log.warn("Failed to send the welcome email: {}", exception.getMessage());
            }
        });
    }

    /**
     * The pseudo is the member's own text, and is escaped: in the HTML of the mail, a markup pseudo would put its links
     * and images under the sender of the project.
     */
    private void deliver(String toAddress, String pseudo, @Nullable String language) {
        Locale locale = language == null ? Locale.FRENCH : Locale.forLanguageTag(language);
        ResourceBundle mail = ResourceBundle.getBundle("i18n.mail", locale, MAIL_BUNDLES);
        String greeting = new MessageFormat(mail.getString("welcome.greeting"), locale).format(new Object[]{pseudo});
        String html = TEMPLATE.formatted(HtmlUtils.htmlEscape(greeting), mail.getString("welcome.body"),
                frontendUrl, mail.getString("welcome.action"));

        mailService.sendHtml(toAddress, mail.getString("welcome.subject"), html);
    }
}
