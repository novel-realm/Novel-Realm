package com.novelrealm.module.notification.push;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.notification.bell.NotificationCreatedEvent;
import com.novelrealm.module.notification.bell.NotificationResponse;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.device.PushDeviceService;
import com.novelrealm.module.notification.read.NotificationReadEvent;

/**
 * Rings the devices of the recipient once the notification is committed, on the threads of the push: the request that
 * posted the message never waits for FCM, and a message rolled back rings nobody.
 *
 * <p>Every visible event uses the same device filter and retry policy. Older clients still need comment
 * locators in the payload. Current clients resolve targets against the inbox before opening them.
 */
@Component
class PushDispatchListener {

    private static final Logger log = LoggerFactory.getLogger(PushDispatchListener.class);

    private static final int MAX_RETRIES = 3;
    private static final String READ_SYNC = "notification-read";
    private static final Duration WINDOW = Duration.ofSeconds(2);
    private final Set<Signal> pending = ConcurrentHashMap.newKeySet();
    private final Semaphore retrySlots = new Semaphore(PushConfig.QUEUED_PUSHES);

    private record Signal(long recipient, String name) {}

    record Delivery(long recipient, String kind, long group, Supplier<Optional<Content>> load) {}

    record Content(Map<String, String> data, BooleanSupplier current) {}

    private final NotificationService notificationService;
    private final PushDeviceService deviceService;
    private final PushPort pushPort;
    private final Executor pushExecutor;
    private final TaskScheduler scheduler;

    PushDispatchListener(
            NotificationService notificationService,
            PushDeviceService deviceService,
            PushPort pushPort,
            @Qualifier(PushConfig.PUSH_EXECUTOR) Executor pushExecutor, TaskScheduler scheduler) {
        this.scheduler = scheduler;
        this.notificationService = notificationService;
        this.deviceService = deviceService;
        this.pushPort = pushPort;
        this.pushExecutor = pushExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onCreated(NotificationCreatedEvent event) {
        long recipient = event.recipientId();
        Supplier<Optional<NotificationResponse>> current = () -> notificationService.find(event.notificationId())
                .filter(row -> !row.read() && !row.actorDeleted());

        submit(recipient, () -> visible(recipient, event.type().name(), event.notificationId(), () ->
                current.get().map(row -> new Content(PushRequest.dataOf(recipient, row),
                        () -> current.get().filter(now -> now.seq().equals(row.seq())
                                && Objects.equals(now.chapterRef(), row.chapterRef())).isPresent()))));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onRead(NotificationReadEvent event) {
        refresh(event.userId(), READ_SYNC);
    }

    /**
     * Tells the devices of a member to read something again, without a sound. A burst, such as the requests a profile
     * accepts by turning public, makes one signal, which a member who stays active never postpones.
     */
    @SuppressWarnings("FutureReturnValueIgnored")
    void refresh(long recipient, String name) {
        Signal signal = new Signal(recipient, name);

        if (!pending.add(signal)) {
            return;
        }

        try {
            scheduler.schedule(() -> dispatch(signal), scheduler.getClock().instant().plus(WINDOW));
        } catch (RuntimeException ex) {
            pending.remove(signal);

            throw ex;
        }
    }

    private void dispatch(Signal signal) {
        pending.remove(signal);
        submit(signal.recipient(), () -> {
            var data = Map.of("recipientId", Long.toString(signal.recipient()), "sync", signal.name());
            deviceService.tokensOf(signal.recipient())
                    .forEach(token -> send(new PushRequest(token, data, false, signal.name())));
        });
    }

    void submit(Long recipient, Runnable dispatch) {
        pushExecutor.execute(() -> {
            try {
                dispatch.run();
            } catch (RuntimeException ex) {
                log.warn("Push for recipient {} not dispatched: {}", recipient, ex.toString());
            }
        });
    }

    /** Load each eligible event once, then recheck its content and device before any retry. */
    void visible(long recipient, String kind, long group, Supplier<Optional<Content>> load) {
        visible(new Delivery(recipient, kind, group, load), deviceService.tokensShowing(recipient, kind));
    }

    void visible(Delivery delivery, List<String> tokens) {
        if (tokens.isEmpty()) {
            return;
        }

        delivery.load().get().ifPresent(content -> {
            for (String token : tokens) {
                send(PushRequest.visible(token, content.data(), delivery.kind(), delivery.group()),
                        () -> deviceService.tokensShowing(delivery.recipient(), delivery.kind()).contains(token)
                                && content.current().getAsBoolean());
            }
        });
    }

    /** One device that fails never keeps the others from ringing. */
    void send(PushRequest request) {
        send(request, () -> true);
    }

    void send(PushRequest request, BooleanSupplier eligible) {
        attempt(request, eligible, 0);
    }

    private void attempt(PushRequest request, BooleanSupplier eligible, int retries) {
        try {
            PushStatus status = pushPort.send(request);

            switch (status) {
                case TOKEN_GONE -> deviceService.forget(request.token());
                case THROTTLED, TRANSIENT -> {
                    if (retries == MAX_RETRIES || !retrySlots.tryAcquire()) {
                        log.warn("Push retry budget exhausted for {}", request.collapseKey());
                    } else {
                        long delay = (status == PushStatus.THROTTLED ? 60L : 10L) << retries;
                        retry(request, eligible, retries + 1, Instant.now().plusSeconds(delay));
                    }
                }
                case FAILED -> log.warn("Push failed for {}", request.collapseKey());
                case SENT, DISABLED -> log.debug("Push for {}: {}", request.collapseKey(), status);
            }
        } catch (RuntimeException ex) {
            log.warn("Push for {} to one device failed: {}", request.collapseKey(), ex.toString());
        }
    }

    /** Limit waiting retries as well as running work during an outage. */
    private void retry(PushRequest request, BooleanSupplier eligible, int next, Instant at) {
        try {
            scheduler.schedule(() -> {
                retrySlots.release();
                pushExecutor.execute(() -> {
                    if (eligible.getAsBoolean()) {
                        attempt(request, eligible, next);
                    }
                });
            }, at);
        } catch (RuntimeException ex) {
            retrySlots.release();

            throw ex;
        }
    }
}
