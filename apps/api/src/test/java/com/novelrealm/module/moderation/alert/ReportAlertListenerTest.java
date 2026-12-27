package com.novelrealm.module.moderation.alert;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.novelrealm.module.account.directory.ReportSubmittedEvent;

class ReportAlertListenerTest {

    private static final String QUEUE = "https://novel.example/admin/moderation";
    private static final String ONE_REPORT = "A new report is waiting: " + QUEUE;
    private static final String TWO_REPORTS = "2 new reports are waiting: " + QUEUE;

    private final DiscordWebhookService discord = mock(DiscordWebhookService.class);
    private final ReportAlertListener listener = new ReportAlertListener(discord, "https://novel.example");

    @BeforeEach
    void aChannelThatAnswers() {
        when(discord.isEnabled()).thenReturn(true);
        when(discord.post(anyString())).thenReturn(true);
    }

    @Test
    void theReportsOfAMinuteMakeOneMessageThatSaysNothingOfThem() {
        report(41);
        report(42);
        listener.tellOfWaiting();
        listener.tellOfWaiting();

        verify(discord).post(TWO_REPORTS);
        verify(discord, times(1)).post(anyString());
    }

    @Test
    void aReportThatComesWhileDiscordAnswersIsNotLost() {
        when(discord.post(anyString())).thenAnswer(call -> {
            report(42);

            return true;
        }).thenReturn(true);

        report(41);
        listener.tellOfWaiting();
        listener.tellOfWaiting();

        verify(discord, times(2)).post(ONE_REPORT);
    }

    @Test
    void aRefusedMessageIsSentAgainAFewTimesWithTheReportsThatCameSince() {
        when(discord.post(anyString())).thenReturn(false);

        report(41);
        listener.tellOfWaiting();
        report(42);
        listener.tellOfWaiting();
        listener.tellOfWaiting();
        listener.tellOfWaiting();

        verify(discord).post(ONE_REPORT);
        verify(discord, times(2)).post(TWO_REPORTS);

        report(43);
        listener.tellOfWaiting();

        verify(discord, times(2)).post(ONE_REPORT);
    }

    @Test
    void withoutAChannelNothingWaits() {
        when(discord.isEnabled()).thenReturn(false);

        report(41);
        listener.tellOfWaiting();

        verify(discord, never()).post(anyString());
    }

    private void report(long id) {
        listener.onSubmitted(new ReportSubmittedEvent(id));
    }
}
