package com.novelrealm.module.discussion.live;

import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.platform.stream.EventStreamService;

/**
 * The live streams of the chapters, one topic per chapter, held by its readers while the chapter is on their screen.
 * A chapter takes any number of readers. The app does not open a stream per chapter: the stream its device already
 * holds follows the chapter, so that it keeps one connection to the server.
 */
@Service
class ChapterLiveService {

    static final String EVENT = "discussion";

    /** The chapters on the screen of one device, the one it reads and the one it turns to. */
    static final int CHAPTERS_PER_DEVICE = 4;

    private static final String TOPIC_PREFIX = "chapter:";

    private final EventStreamService streams;
    private final ChapterLookupService chapterCatalog;
    private final UserDirectoryService userDirectory;

    ChapterLiveService(EventStreamService streams, ChapterLookupService chapterCatalog,
            UserDirectoryService userDirectory) {
        this.streams = streams;
        this.chapterCatalog = chapterCatalog;
        this.userDirectory = userDirectory;
    }

    /**
     * Empty when the chapter does not exist, rather than an exception: an error body could not be written as an event
     * stream, the only type the client of a stream accepts.
     */
    Optional<SseEmitter> open(String email, Long chapterId) {
        if (!chapterCatalog.exists(chapterId)) {
            return Optional.empty();
        }

        return Optional.of(streams.openMember(userDirectory.requireIdByEmail(email), null, topicOf(chapterId)));
    }

    /**
     * The open stream of the user's device follows the chapter.
     *
     * @return false when the device has no open stream
     * @throws ChapterNotFoundException when the chapter does not exist
     */
    boolean follow(String email, Long chapterId, String device) {
        if (!chapterCatalog.exists(chapterId)) {
            throw new ChapterNotFoundException(chapterId);
        }

        return streams.follow(deviceOf(email, device), topicOf(chapterId), CHAPTERS_PER_DEVICE);
    }

    void unfollow(String email, Long chapterId, String device) {
        streams.unfollow(deviceOf(email, device), topicOf(chapterId));
    }

    void announce(DiscussionChangedEvent event) {
        ChapterLiveResponse change = ChapterLiveResponse.from(event);

        streams.publish(topicOf(event.chapterId()), EVENT, () -> change);
    }

    static String topicOf(Long chapterId) {
        return TOPIC_PREFIX + chapterId;
    }

    private String deviceOf(String email, String device) {
        // The name of a device the client named is never null.
        return Objects.requireNonNull(EventStreamService.deviceOf(userDirectory.requireIdByEmail(email), device));
    }
}
