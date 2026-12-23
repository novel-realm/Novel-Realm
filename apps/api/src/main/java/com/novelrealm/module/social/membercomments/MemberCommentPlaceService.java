package com.novelrealm.module.social.membercomments;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.social.membercomments.MemberCommentResponse.MemberCommentKind;
import com.novelrealm.module.social.membercomments.MemberCommentsService.MemberCommentRow;

/**
 * Finishes a page of comments: the passage a passage comment hangs on, and the mentions of the open comments, those the
 * viewer sees in the discussion too. A passage comment stands where it was written, with the start of its block it kept
 * then; the server holds no text of a chapter, so one written before the excerpts were kept has none.
 */
@Service
class MemberCommentPlaceService {

    private final MentionService mentions;
    private final LocatorService locators;

    MemberCommentPlaceService(MentionService mentions, LocatorService locators) {
        this.mentions = mentions;
        this.locators = locators;
    }

    List<MemberCommentResponse> describe(List<MemberCommentRow> rows, long viewer) {
        Map<Long, List<MentionResponse>> underChapters = mentions(rows, MemberCommentKind.CHAPTER, viewer);
        Map<Long, List<MentionResponse>> onPassages = mentions(rows, MemberCommentKind.PASSAGE, viewer);
        LocatorProjection located = locators.locate(rows.stream().map(MemberCommentRow::place).toList(),
                MemberCommentRow.Place::novelId, MemberCommentRow.Place::chapterId);

        return rows.stream().map(row -> describe(row,
                (row.kind() == MemberCommentKind.CHAPTER ? underChapters : onPassages).getOrDefault(row.id(), List.of()),
                located)).toList();
    }

    private static MemberCommentResponse describe(
            MemberCommentRow row, List<MentionResponse> mentions, LocatorProjection located) {
        var anchor = row.anchor();
        var content = row.content();
        var place = row.place();
        var standing = row.standing();
        var chapter = located.chapter(place.chapterId());

        return new MemberCommentResponse(row.id(), row.kind(), place.novelId(), place.novelTitle(), place.coverUrl(),
                place.chapterId(), place.chapterNumber(), place.chapterTitle(), anchor.storedIndex(),
                content == null ? null : anchor.excerpt(),
                content == null ? null : content.body(), content == null ? null : content.gifUrl(),
                content == null ? null : content.gifPreviewUrl(), mentions,
                standing.reply(), standing.edited(), standing.likes(), standing.replyCount(), standing.createdAt(),
                content == null, standing.spoiler(), anchor.hash(), anchor.prevHash(), anchor.nextHash(),
                located.novel(place.novelId(), place.chapterId()),
                content == null && chapter != null ? chapter.untitled() : chapter);
    }

    /** The mentions of the open comments of a kind, by comment: the ids of the two kinds overlap. */
    private Map<Long, List<MentionResponse>> mentions(List<MemberCommentRow> rows, MemberCommentKind kind, long viewer) {
        List<Long> open = rows.stream().filter(row -> row.kind() == kind && row.content() != null)
                .map(MemberCommentRow::id).toList();

        return mentions.mentionsOf(kind.source(), open, viewer);
    }
}
