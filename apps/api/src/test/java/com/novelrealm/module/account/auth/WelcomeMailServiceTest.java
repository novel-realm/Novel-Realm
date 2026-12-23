package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import com.novelrealm.platform.mail.MailService;

class WelcomeMailServiceTest {

    private final MailService mailService = mock(MailService.class);
    private final WelcomeMailService welcomeMail = new WelcomeMailService(mailService, "https://novel.example");

    @Test
    void theWelcomeMailGreetsThePseudoAndLinksToTheSite() {
        welcomeMail.send("alice@example.com", "Alice", null);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("alice@example.com"), eq("Bienvenue sur Novel Realm !"), html.capture());
        assertThat(html.getValue()).contains("Bienvenue, Alice !", "Votre compte a bien été créé.", "Commencer à lire",
                "href=\"https://novel.example/login\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de-DE"})
    void englishIsUsedForEnglishAndLanguagesWithoutATemplate(String language) {
        welcomeMail.send("alice@example.com", "Alice", language);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("alice@example.com"), eq("Welcome to Novel Realm!"), html.capture());
        assertThat(html.getValue()).contains("Welcome, Alice!", "Your account is ready.", "Start reading");
    }

    @Test
    void aPseudoMadeOfMarkupReachesTheMailAsText() {
        welcomeMail.send("mallory@example.com", "<a href=//ev.il>Reset</a>", "fr-CA");

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("mallory@example.com"), eq("Bienvenue sur Novel Realm !"), html.capture());
        assertThat(html.getValue())
                .contains("Bienvenue, &lt;a href=//ev.il&gt;Reset&lt;/a&gt; !")
                .doesNotContain("<a href=//ev.il>");
    }
}
