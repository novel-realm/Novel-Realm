package com.novelrealm.module.discussion.live;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import com.novelrealm.platform.stream.EventStreamService;

/**
 * The discussion of a chapter as server-sent events, while a reader has it on screen: an event {@code discussion}
 * after each message posted, edited or deleted under the chapter or on one of its passages, and after each reaction or
 * vote on one, a comment {@code :ping} every 25 seconds, and the end of the stream after 30 minutes, when the client
 * reconnects. A chapter that does not exist answers 404 without a body.
 *
 * <p>The app opens no stream of its own for a chapter: the messaging stream of its device follows the chapter while it
 * is on screen ({@code PUT}), and leaves it after ({@code DELETE}), so that an app holds one connection to the server.
 */
@RestController
@RequestMapping("/api/chapters")
class ChapterLiveController {

    private static final String DEVICE = "The id of the installation that opened the messaging stream "
            + "(GET /api/messaging/stream)";

    private final ChapterLiveService liveService;

    ChapterLiveController(ChapterLiveService liveService) {
        this.liveService = liveService;
    }

    @GetMapping(path = "/{chapterId}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiResponse(
            responseCode = "200",
            description = "Events named discussion, whose data is this body",
            content = @Content(
                    mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(implementation = ChapterLiveResponse.class)))
    @ApiResponse(responseCode = "404", description = "The chapter does not exist", content = @Content)
    ResponseEntity<SseEmitter> live(@PathVariable Long chapterId, Authentication authentication) {
        return liveService.open(authentication.getName(), chapterId)
                .map(EventStreamService::response)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{chapterId}/live")
    @ApiResponse(responseCode = "204", description = "The stream of the device follows the chapter")
    @ApiResponse(responseCode = "404", description = "The chapter does not exist")
    @ApiResponse(responseCode = "409", description = "The device has no stream open: it follows the chapter again once"
            + " its stream is open")
    ResponseEntity<Void> follow(@PathVariable Long chapterId, @RequestParam @Parameter(description = DEVICE)
            @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") String device, Authentication authentication) {
        boolean followed = liveService.follow(authentication.getName(), chapterId, device);

        return ResponseEntity.status(followed ? HttpStatus.NO_CONTENT : HttpStatus.CONFLICT).build();
    }

    @DeleteMapping("/{chapterId}/live")
    @ApiResponse(responseCode = "204", description = "The stream of the device no longer follows the chapter")
    ResponseEntity<Void> unfollow(@PathVariable Long chapterId, @RequestParam @Parameter(description = DEVICE)
            @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") String device, Authentication authentication) {
        liveService.unfollow(authentication.getName(), chapterId, device);

        return ResponseEntity.noContent().build();
    }
}
