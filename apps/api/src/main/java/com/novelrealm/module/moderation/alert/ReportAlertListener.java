package com.novelrealm.module.moderation.alert;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.account.directory.ReportSubmittedEvent;

/**
 * Tells the Discord channel of the team that reports wait, with the page of the queue: neither who reported, nor whom,
 * nor what, which stay in the admin space.
 */
@Component
class ReportAlertListener {

    /** The queue of the admin space, {@code paths.admin.moderation} of the web site. */
    private static final String QUEUE_PATH = "/admin/moderation";

    static final int TRIES = 3;

    private final DiscordWebhookService discord;
    private final String queue;
    private final AtomicInteger waiting = new AtomicInteger();

    /** Read and written by {@link #tellOfWaiting} alone, whose runs never overlap. */
    private int refusals;

    ReportAlertListener(DiscordWebhookService discord, @Value("${app.frontend-url}") String frontendUrl) {
        this.discord = discord;
        this.queue = frontendUrl + QUEUE_PATH;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onSubmitted(ReportSubmittedEvent event) {
        if (discord.isEnabled()) {
            waiting.incrementAndGet();
        }
    }

    /**
     * The reports of a minute make one message. One that Discord refuses leaves again the minute after, with those that
     * came since, and is given up after {@link #TRIES} tries.
     */
    @Scheduled(fixedDelayString = "PT1M")
    void tellOfWaiting() {
        int reports = waiting.get();

        if (reports == 0) {
            return;
        }

        if (!discord.post(messageOf(reports)) && ++refusals < TRIES) {
            return;
        }

        refusals = 0;
        waiting.addAndGet(-reports);
    }

    private String messageOf(int reports) {
        return (reports == 1 ? "A new report is waiting: " : reports + " new reports are waiting: ") + queue;
    }
}
