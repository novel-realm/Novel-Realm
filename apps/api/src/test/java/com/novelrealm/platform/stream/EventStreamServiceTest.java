package com.novelrealm.platform.stream;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class EventStreamServiceTest {

    private static final String BELL = "notifications:1";
    private static final String OTHER_BELL = "notifications:2";
    private static final String CHAPTER = "chapter:7";
    private static final int LIMIT = 5;
    private static final String PING = ":ping\n\n";
    /** Enough rounds for a follow and a leave of the same topic to meet within a few milliseconds. */
    private static final int RACE_ROUNDS = 20_000;

    private final List<RecordingEmitter> emitters = new ArrayList<>();
    private final EventStreamService streams = new EventStreamService(Runnable::run, 10) {
        @Override
        SseEmitter newEmitter() {
            RecordingEmitter emitter = new RecordingEmitter();
            emitters.add(emitter);

            return emitter;
        }
    };

    @Test
    void directChaptersAndDevicesShareOneMemberBudgetWithoutLimitingOtherReaders() {
        streams.openMember(1L, null, CHAPTER);
        streams.openMember(2L, null, CHAPTER);

        for (int chapter = 0; chapter < 10; chapter++) {
            streams.openMember(1L, null, "other:" + chapter);
        }

        assertThat(emitters.getFirst().completed).isTrue();
        assertThat(streams.openStreams(CHAPTER)).isEqualTo(1);
        assertThat(streams.openStreams("member:1")).isEqualTo(10);
    }

    @Test
    void legacyStreamsCannotEvictTheMemberPhone() {
        streams.openMember(1L, "phone", BELL, "messaging:1");

        for (int chapter = 0; chapter < 15; chapter++) {
            streams.openMember(1L, null, "other:" + chapter);
        }

        assertThat(emitters.getFirst().completed).isFalse();
        assertThat(streams.openStreams("member:1")).isEqualTo(10);
        assertThat(streams.openStreams(BELL)).isOne();
    }

    @Test
    void aReconnectKeepsTheBellAndDropsOnlyTheOldChapterSubscriptions() {
        streams.openMember(1L, "phone", BELL, "messaging:1");
        streams.follow("1/phone", CHAPTER, 1);
        streams.follow("1/phone", "chapter:8", 1);

        assertThat(streams.openStreams(BELL)).isOne();

        streams.openMember(1L, "phone", BELL, "messaging:1");

        assertThat(streams.openStreams("chapter:8")).isZero();
        assertThat(streams.openStreams(BELL)).isOne();

        streams.closeMember(1L);

        assertThat(streams.openStreams(BELL)).isZero();
        assertThat(streams.openStreams("messaging:1")).isZero();
    }

    @Test
    void aStreamIsPingedAsItOpensSoThatItsHeadersLeaveAtOnce() {
        streams.open(BELL, LIMIT);

        assertThat(emitters.getLast().sent).containsExactly(PING);
    }

    @Test
    void anEventReachesEveryStreamOfItsTopicAndNoOther() {
        RecordingEmitter firstTab = open(BELL);
        RecordingEmitter secondTab = open(BELL);
        RecordingEmitter otherUser = open(OTHER_BELL);

        streams.publish(BELL, "notification", () -> "payload");

        assertThat(firstTab.sent).containsExactly("event:notification\ndata: payload\n\n");
        assertThat(secondTab.sent).containsExactly("event:notification\ndata: payload\n\n");
        assertThat(otherUser.sent).isEmpty();
    }

    @Test
    void aTopicWithoutStreamReadsNoData() {
        List<String> reads = new ArrayList<>();

        streams.publish(BELL, "notification", () -> reads.add("read"));

        assertThat(reads).isEmpty();
    }

    @Test
    void anEventWhoseDataCannotBeReadIsDroppedWithoutClosingTheStream() {
        RecordingEmitter tab = open(BELL);

        streams.publish(BELL, "notification", () -> {
            throw new IllegalStateException("database down");
        });

        assertThat(tab.sent).isEmpty();
        assertThat(tab.completed).isFalse();
        assertThat(streams.openStreams(BELL)).isEqualTo(1);
    }

    @Test
    void aStreamOpenedPastTheLimitClosesTheOldest() {
        List<RecordingEmitter> tabs = new ArrayList<>();

        for (int tab = 0; tab <= LIMIT; tab++) {
            tabs.add(open(BELL));
        }

        assertThat(tabs.getFirst().completed).isTrue();
        assertThat(tabs.subList(1, tabs.size())).noneMatch(tab -> tab.completed);
        assertThat(streams.openStreams(BELL)).isEqualTo(LIMIT);
    }

    @Test
    void aDeviceThatOpensAStreamAgainEndsItsPreviousOneOnly() {
        RecordingEmitter phone = open(BELL, "phone");
        RecordingEmitter tablet = open(BELL, "tablet");

        RecordingEmitter phoneAgain = open(BELL, "phone");

        assertThat(phone.completed).isTrue();
        assertThat(tablet.completed).isFalse();
        assertThat(phoneAgain.completed).isFalse();
        assertThat(streams.openStreams(BELL)).isEqualTo(2);
    }

    @Test
    void aDeviceReconnectingPastTheLimitNeverEvictsTheOtherDevices() {
        List<RecordingEmitter> others = new ArrayList<>();

        for (int device = 1; device < LIMIT; device++) {
            others.add(open(BELL, "device-" + device));
        }

        for (int reconnection = 0; reconnection < LIMIT * 2; reconnection++) {
            open(BELL, "phone");
        }

        assertThat(others).noneMatch(other -> other.completed);
        assertThat(streams.openStreams(BELL)).isEqualTo(LIMIT);
    }

    @Test
    void theSameDeviceOnAnotherTopicKeepsBothStreams() {
        RecordingEmitter mine = open(BELL, "phone");
        RecordingEmitter other = open(OTHER_BELL, "phone");

        assertThat(mine.completed).isFalse();
        assertThat(other.completed).isFalse();
    }

    @Test
    void aStreamThatCannotBeWrittenLeavesItsTopicAndTheOthersStillReceive() {
        RecordingEmitter gone = open(BELL);
        RecordingEmitter tab = open(BELL);
        gone.failing = true;

        streams.publish(BELL, "notification", () -> "first");
        streams.publish(BELL, "notification", () -> "second");

        assertThat(gone.failedWithError).isTrue();
        assertThat(tab.sent).hasSize(2);
        assertThat(streams.openStreams(BELL)).isEqualTo(1);
    }

    @Test
    void aStreamThatCompletesTimesOutOrFailsLeavesItsTopic() {
        RecordingEmitter completed = open(BELL);
        RecordingEmitter timedOut = open(BELL);
        RecordingEmitter failed = open(BELL);

        completed.completionCallback.run();
        timedOut.timeoutCallback.run();
        failed.errorCallback.accept(new IOException("Broken pipe"));

        assertThat(timedOut.completed).isTrue();
        assertThat(streams.openStreams(BELL)).isZero();
    }

    @Test
    void theHeartbeatPingsEveryOpenStream() {
        RecordingEmitter tab = open(BELL);
        RecordingEmitter otherUser = open(OTHER_BELL);

        streams.heartbeat();

        assertThat(tab.sent).containsExactly(PING);
        assertThat(otherUser.sent).containsExactly(PING);
    }

    @Test
    void closingATopicCompletesItsStreamsOnly() {
        RecordingEmitter tab = open(BELL);
        RecordingEmitter otherUser = open(OTHER_BELL);

        streams.close(BELL);

        assertThat(tab.completed).isTrue();
        assertThat(otherUser.completed).isFalse();
        assertThat(streams.openStreams(BELL)).isZero();
    }

    @Test
    void stoppingTheApplicationCompletesEveryStream() {
        RecordingEmitter tab = open(BELL);
        RecordingEmitter otherUser = open(OTHER_BELL);

        streams.closeAll();

        assertThat(tab.completed).isTrue();
        assertThat(otherUser.completed).isTrue();
        assertThat(streams.openStreams(OTHER_BELL)).isZero();
    }

    @Test
    void theStreamOfADeviceFollowsATopicUntilTheDeviceLeavesIt() {
        RecordingEmitter phone = open(BELL, "phone");

        boolean followed = streams.follow("phone", CHAPTER, LIMIT);
        streams.publish(CHAPTER, "discussion", () -> "first");
        streams.unfollow("phone", CHAPTER);
        streams.publish(CHAPTER, "discussion", () -> "second");

        assertThat(followed).isTrue();
        assertThat(phone.sent).containsExactly("event:discussion\ndata: first\n\n");
        assertThat(streams.openStreams(CHAPTER)).isZero();
    }

    @Test
    void aDeviceWithoutAnOpenStreamFollowsNothing() {
        open(BELL, "phone");

        assertThat(streams.follow("tablet", CHAPTER, LIMIT)).isFalse();
        assertThat(streams.openStreams(CHAPTER)).isZero();
    }

    @Test
    void aStreamThatEndsLeavesTheTopicsItFollowsAndItsDeviceFollowsNothingMore() {
        RecordingEmitter phone = open(BELL, "phone");
        streams.follow("phone", CHAPTER, LIMIT);

        phone.completionCallback.run();

        assertThat(streams.openStreams(CHAPTER)).isZero();
        assertThat(streams.follow("phone", CHAPTER, LIMIT)).isFalse();
    }

    @Test
    void aDeviceThatReconnectsFollowsWithItsNewStreamOnly() {
        RecordingEmitter before = open(BELL, "phone");
        streams.follow("phone", CHAPTER, LIMIT);
        RecordingEmitter after = open(BELL, "phone");

        streams.follow("phone", CHAPTER, LIMIT);
        streams.publish(CHAPTER, "discussion", () -> "changed");

        assertThat(before.sent).isEmpty();
        assertThat(after.sent).containsExactly("event:discussion\ndata: changed\n\n");
        assertThat(streams.openStreams(CHAPTER)).isEqualTo(1);
    }

    @Test
    void pastTheLimitADeviceLeavesTheTopicItFollowedFirst() {
        open(BELL, "phone");

        streams.follow("phone", "chapter:1", 2);
        streams.follow("phone", "chapter:2", 2);
        streams.follow("phone", "chapter:3", 2);

        assertThat(streams.openStreams("chapter:1")).isZero();
        assertThat(streams.openStreams("chapter:2")).isEqualTo(1);
        assertThat(streams.openStreams("chapter:3")).isEqualTo(1);
    }

    @Test
    void aDeviceThatFollowsATopicAsTheLastOtherLeavesItStaysInIt() throws Exception {
        open(BELL, "phone");
        open(OTHER_BELL, "tablet");
        CyclicBarrier together = new CyclicBarrier(2);
        int lost = 0;

        try (ExecutorService devices = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < RACE_ROUNDS; round++) {
                streams.follow("phone", CHAPTER, LIMIT);

                Future<?> leaving = devices.submit(() -> {
                    together.await();
                    streams.unfollow("phone", CHAPTER);

                    return null;
                });

                Future<?> following = devices.submit(() -> {
                    together.await();

                    return streams.follow("tablet", CHAPTER, LIMIT);
                });

                leaving.get();
                following.get();

                lost += streams.openStreams(CHAPTER) == 1 ? 0 : 1;
                streams.unfollow("tablet", CHAPTER);
            }
        }

        assertThat(lost).isZero();
    }

    @Test
    void theHeartbeatPingsAStreamOnceWhateverTheTopicsItFollows() {
        RecordingEmitter phone = open(BELL, "phone");
        streams.follow("phone", CHAPTER, LIMIT);
        streams.follow("phone", "chapter:8", LIMIT);

        streams.heartbeat();

        assertThat(phone.sent).containsExactly(PING);
    }

    @Test
    void theDevicesOfTwoUsersNeverMeetEvenUnderTheSameId() {
        assertThat(EventStreamService.deviceOf(1, "phone")).isNotEqualTo(EventStreamService.deviceOf(2, "phone"));
        assertThat(EventStreamService.deviceOf(1, null)).isNull();
    }

    @Test
    void theResponseOfAStreamKeepsItOutOfCachesAndProxyBuffers() {
        SseEmitter emitter = new SseEmitter();

        ResponseEntity<SseEmitter> response = EventStreamService.response(emitter);

        assertThat(response.getBody()).isSameAs(emitter);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL))
                .isEqualTo(CacheControl.noCache().getHeaderValue());
        assertThat(response.getHeaders().getFirst("X-Accel-Buffering")).isEqualTo("no");
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.TEXT_EVENT_STREAM);
    }

    @Test
    void aStreamLastsHalfAnHour() {
        open(BELL);

        assertThat(emitters.getFirst().getTimeout()).isEqualTo(30 * 60 * 1_000L);
    }

    /** Opens a stream and forgets the ping of its opening, which a test of its own covers. */
    private RecordingEmitter open(String topic) {
        return open(topic, null);
    }

    private RecordingEmitter open(String topic, @Nullable String device) {
        streams.open(topic, device, LIMIT);
        RecordingEmitter emitter = emitters.getLast();
        emitter.sent.clear();

        return emitter;
    }

    /** An emitter outside any request, which records what it is sent and holds its callbacks for the test to run. */
    private static final class RecordingEmitter extends SseEmitter {

        private final List<String> sent = new ArrayList<>();
        private Runnable completionCallback = () -> { };
        private Runnable timeoutCallback = () -> { };
        private Consumer<Throwable> errorCallback = error -> { };
        private boolean failing;
        private boolean completed;
        private boolean failedWithError;

        RecordingEmitter() {
            super(EventStreamService.TIMEOUT.toMillis());
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (failing) {
                throw new IOException("Broken pipe");
            }

            sent.add(builder.build().stream()
                    .map(part -> String.valueOf(part.getData()))
                    .collect(Collectors.joining()));
        }

        @Override
        public synchronized void onCompletion(Runnable callback) {
            completionCallback = callback;
        }

        @Override
        public synchronized void onTimeout(Runnable callback) {
            timeoutCallback = callback;
        }

        @Override
        public synchronized void onError(Consumer<Throwable> callback) {
            errorCallback = callback;
        }

        @Override
        public synchronized void complete() {
            completed = true;
            completionCallback.run();
        }

        @Override
        public synchronized void completeWithError(Throwable failure) {
            failedWithError = true;
            errorCallback.accept(failure);
        }
    }
}
