package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.ArrayDeque;
import java.util.Queue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;

import com.novelrealm.platform.mail.MailService;

class WelcomeMailServiceTest {

    private final MailService mailService = mock(MailService.class);
    private final Queue<Runnable> background = new ArrayDeque<>();
    private final WelcomeMailService welcomeMail =
            new WelcomeMailService(mailService, background::add, "https://novel.example");

    @Test
    void theMailLeavesInTheBackgroundAndItsFailureStaysThere() {
        doThrow(new MailSendException("down")).when(mailService).sendHtml(anyString(), anyString(), anyString());

        welcomeMail.send("alice@example.com", "Alice", null);

        verifyNoInteractions(mailService);
        assertThatCode(background.remove()::run).doesNotThrowAnyException();
        verify(mailService).sendHtml(eq("alice@example.com"), anyString(), anyString());
    }

    @Test
    void theWelcomeMailGreetsThePseudoAndLinksToTheSite() {
        welcomeMail.send("alice@example.com", "Alice", null);
        background.remove().run();

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("alice@example.com"), eq("Bienvenue sur Novel Realm !"), html.capture());
        assertThat(html.getValue()).contains("Bienvenue, Alice !", "Votre compte a bien été créé.", "Commencer à lire",
                "href=\"https://novel.example/login\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "de-DE"})
    void englishIsUsedForEnglishAndLanguagesWithoutATemplate(String language) {
        welcomeMail.send("alice@example.com", "Alice", language);
        background.remove().run();

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("alice@example.com"), eq("Welcome to Novel Realm!"), html.capture());
        assertThat(html.getValue()).contains("Welcome, Alice!", "Your account is ready.", "Start reading");
    }

    @Test
    void aPseudoMadeOfMarkupReachesTheMailAsText() {
        welcomeMail.send("mallory@example.com", "<a href=//ev.il>Reset</a>", "fr-CA");
        background.remove().run();

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("mallory@example.com"), eq("Bienvenue sur Novel Realm !"), html.capture());
        assertThat(html.getValue())
                .contains("Bienvenue, &lt;a href=//ev.il&gt;Reset&lt;/a&gt; !")
                .doesNotContain("<a href=//ev.il>");
    }
}
