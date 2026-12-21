package com.novelrealm.platform.stream;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

/**
 * The server-sent event streams open on this instance, grouped by topic, such as the bell of one user or the
 * discussion of one chapter. They live in memory: an instance only reaches the clients connected to it, which is the
 * whole audience while the API runs as one instance.
 *
 * <p>A stream ends after {@link #TIMEOUT}, and its client reconnects. A comment line {@code :ping} goes to a stream as
 * it opens, then to every stream every 25 seconds, so that no proxy closes a quiet connection and a client that left
 * is found out at the next write.
 * The writes run on the threads of {@link #EXECUTOR}, never on the thread that publishes: a slow client never holds a
 * request or a transaction. A stream that completes, times out, fails, or cannot be written to leaves its topic.
 *
 * <p>A stream may name the device that opened it. A device reads one stream of a topic at a time, so the stream it opens
 * replaces the one it opened before, which it has stopped reading, without waiting for a write to find that out.
 *
 * <p>The stream of a device may also follow other topics, such as the discussion of the chapter it reads, so that an
 * app holds one connection rather than one per topic: each open stream costs a connection of the server and about
 * 107 KB of heap. A followed topic sends to that stream as to its own, until the device leaves it or the stream ends.
 */
@Service
public class EventStreamService {

    /** The name of the executor bean that writes to the streams. */
    public static final String EXECUTOR = "eventStreamExecutor";

    public static final Duration TIMEOUT = Duration.ofMinutes(30);

    /** Asks the proxies in front of the API, nginx first, to pass each event through at once rather than buffer it. */
    static final String NO_PROXY_BUFFERING = "X-Accel-Buffering";

    private static final Logger log = LoggerFactory.getLogger(EventStreamService.class);

    private static final long HEARTBEAT_SECONDS = 25;
    private static final String PING = "ping";

    private final Map<String, Deque<Stream>> streams = new ConcurrentHashMap<>();
    private final Map<String, Stream> devices = new ConcurrentHashMap<>();
    private final Executor executor;

    private final int maxDevices;

    EventStreamService(@Qualifier(EXECUTOR) Executor executor, @Value("${app.live.max-devices:10}") int maxDevices) {
        this.maxDevices = maxDevices;
        this.executor = executor;
    }

    /**
     * The response that opens a stream: the emitter, with the headers that keep the events out of every cache and
     * buffer on the way.
     */
    public static ResponseEntity<SseEmitter> response(SseEmitter emitter) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .header(NO_PROXY_BUFFERING, "no")
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(emitter);
    }

    /** All routes share the member budget. Following another topic on the same connection uses no extra slot. */
    public SseEmitter openMember(long member, @Nullable String device, String... subscriptions) {
        return open("member:" + member, deviceOf(member, device), Math.max(1, maxDevices), subscriptions);
    }

    public void closeMember(long member) {
        close("member:" + member);
    }

    public static String bell(long member) {
        return "notifications:" + member;
    }

    SseEmitter open(String topic, int limit) {
        return open(topic, null, limit);
    }

    SseEmitter open(String topic, @Nullable String device, int limit, String... subscriptions) {
        Stream opened = new Stream(newEmitter(), topic, device, List.of(subscriptions));
        SseEmitter emitter = opened.emitter();
        emitter.onCompletion(() -> drop(opened));
        emitter.onTimeout(() -> {
            drop(opened);
            emitter.complete();
        });
        emitter.onError(error -> drop(opened));

        List<Stream> evicted = new ArrayList<>();
        streams.compute(topic, (key, open) -> {
            Deque<Stream> joined = open == null ? new ConcurrentLinkedDeque<>() : open;
            joined.stream().filter(stream -> stream.openedBy(device)).forEach(evicted::add);
            joined.removeAll(evicted);
            joined.addLast(opened);

            while (joined.size() > limit) {
                Stream oldest = joined.stream().filter(stream -> stream.device() == null)
                        .findFirst().orElseGet(joined::getFirst);
                joined.remove(oldest);
                evicted.add(oldest);
            }

            if (device != null) {
                devices.put(device, opened);
            }

            return joined;
        });

        synchronized (opened) {
            if (!opened.closed && !evicted.contains(opened)) opened.subscriptions.forEach(name -> join(name, opened));
        }

        // Outside compute: completing an emitter runs its callbacks, which update this same topic.
        evicted.forEach(stream -> {
            drop(stream);
            stream.emitter().complete();
        });

        // A first ping sends the headers at once: without it they wait for the first event, and the client for them.
        if (!evicted.contains(opened)) send(opened, SseEmitter.event().comment(PING));

        return emitter;
    }

    /**
     * The device's open stream follows the topic too, until {@link #unfollow} or its end. Past {@code limit} topics
     * followed, the device leaves the one it followed first: a device follows what is on its screen, not its history.
     *
     * @return false when the device has no open stream, as while it reconnects: it follows the topic again once open
     */
    public boolean follow(String device, String topic, int limit) {
        Stream stream = devices.get(device);

        if (stream == null) {
            return false;
        }

        synchronized (stream) {
            if (stream.closed) return false;

            if (stream.follow(topic)) join(topic, stream);

            stream.followedBeyond(limit).forEach(left -> leave(left, stream));

            return true;
        }
    }

    private void join(String topic, Stream stream) {
        streams.compute(topic, (key, open) -> {
            Deque<Stream> joined = open == null ? new ConcurrentLinkedDeque<>() : open;
            joined.addLast(stream);

            return joined;
        });
    }

    /** The device's open stream no longer follows the topic; nothing happens when it did not. */
    public void unfollow(String device, String topic) {
        Stream stream = devices.get(device);

        if (stream == null) return;

        synchronized (stream) {
            if (stream.unfollow(topic)) leave(topic, stream);
        }
    }

    /**
     * The name of a device among every user's: the id an app draws is only unique to the user, and a user may follow
     * topics with their own devices only.
     */
    public static @Nullable String deviceOf(long user, @Nullable String device) {
        return device == null ? null : user + "/" + device;
    }

    /**
     * Sends the event to every stream of the topic, from the threads of the streams. The data is computed there, once
     * for all the streams, and only when the topic has a stream: a topic nobody listens to costs nothing.
     */
    public void publish(String topic, String name, Supplier<?> data) {
        if (!streams.containsKey(topic)) {
            return;
        }

        executor.execute(() -> deliver(topic, name, data));
    }

    /** Completes every stream of the topic, such as those of an account just deleted. */
    public void close(String topic) {
        Deque<Stream> closed = streams.remove(topic);

        if (closed != null) {
            closed.forEach(stream -> {
                drop(stream);
                stream.emitter().complete();
            });
        }
    }

    @Scheduled(fixedRate = HEARTBEAT_SECONDS, timeUnit = TimeUnit.SECONDS)
    void heartbeat() {
        if (streams.isEmpty()) {
            return;
        }

        // A stream sits in the topics it follows too: one ping each is enough.
        executor.execute(() -> streams.values().stream().flatMap(Deque::stream).distinct()
                .forEach(stream -> send(stream, SseEmitter.event().comment(PING))));
    }

    /**
     * Completes every stream when the application stops, before the web server waits for the requests under way: an
     * open stream would otherwise hold the graceful shutdown until its end.
     */
    @EventListener(ContextClosedEvent.class)
    void closeAll() {
        List.copyOf(streams.keySet()).forEach(this::close);
    }

    int openStreams(String topic) {
        Deque<Stream> open = streams.get(topic);

        return open == null ? 0 : open.size();
    }

    SseEmitter newEmitter() {
        return new SseEmitter(TIMEOUT.toMillis());
    }

    private void deliver(String topic, String name, Supplier<?> data) {
        Deque<Stream> open = streams.get(topic);

        if (open == null) {
            return;
        }

        Object payload;

        try {
            payload = data.get();
        } catch (RuntimeException failure) {
            log.warn("Event {} of a stream not sent: its data could not be read", name, failure);

            return;
        }

        // One builder per stream: a builder is consumed by the send it is given to.
        open.forEach(stream -> send(stream, SseEmitter.event().name(name).data(payload, MediaType.APPLICATION_JSON)));
    }

    private void send(Stream stream, SseEventBuilder event) {
        try {
            stream.emitter().send(event);
        } catch (IOException | IllegalStateException failure) {
            drop(stream);
            stream.emitter().completeWithError(failure);
        }
    }

    /** The stream leaves its topic and those it follows, and its device no longer reaches it. */
    private void drop(Stream stream) {
        leave(stream.topic(), stream);

        synchronized (stream) {
            stream.closed = true;
            stream.subscriptions.forEach(topic -> leave(topic, stream));
            stream.followed().forEach(topic -> leave(topic, stream));
        }

        if (stream.device() != null) {
            devices.remove(stream.device(), stream);
        }
    }

    private void leave(String topic, Stream left) {
        streams.computeIfPresent(topic, (key, open) -> {
            open.removeIf(stream -> stream == left);

            return open.isEmpty() ? null : open;
        });
    }

    /** An open stream: its own topic, and the topics it follows in the order it followed them. */
    private static final class Stream {

        private final SseEmitter emitter;
        private final String topic;
        private final @Nullable String device;
        private boolean closed;
        private final List<String> subscriptions;
        private final Set<String> followed = new LinkedHashSet<>();

        Stream(SseEmitter emitter, String topic, @Nullable String device, List<String> subscriptions) {
            this.subscriptions = subscriptions;
            this.emitter = emitter;
            this.topic = topic;
            this.device = device;
        }

        SseEmitter emitter() {
            return emitter;
        }

        String topic() {
            return topic;
        }

        @Nullable String device() {
            return device;
        }

        boolean openedBy(@Nullable String other) {
            return device != null && device.equals(other);
        }

        synchronized List<String> followed() {
            return List.copyOf(followed);
        }

        /** Whether the topic is new to this stream. */
        synchronized boolean follow(String other) {
            return !other.equals(topic) && followed.add(other);
        }

        synchronized boolean unfollow(String other) {
            return followed.remove(other);
        }

        /** Forgets the topics followed first past the limit, and answers them. */
        synchronized List<String> followedBeyond(int limit) {
            List<String> dropped = new ArrayList<>();
            Iterator<String> oldest = followed.iterator();

            while (followed.size() - dropped.size() > limit && oldest.hasNext()) {
                dropped.add(oldest.next());
            }

            dropped.forEach(followed::remove);

            return dropped;
        }
    }
}
