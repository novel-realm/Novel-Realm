package com.novelrealm.module.moderation.casefile;

import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.CLEAR_PROFILE;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.DISMISS;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.HIDE;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.HIDE_UNTIL_CHAPTER;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.MARK_SPOILER;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.WARN;

import java.util.List;
import java.util.stream.Stream;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/** A case and what a decision about it needs. {@code oldestReport} holds its place in the queue, and its pictures. */
public record OpenCaseProjection(ModerationCaseResponse summary, long targetId, long oldestReport, CasePlaceProjection place) {

    /** The advised move comes first. */
    public List<ModerationMoveKind> moves() {
        List<ModerationMoveKind> own = switch (summary.kind()) {
            case CHAPTER_COMMENT, PASSAGE_COMMENT, REPLY, REVIEW -> place.marked() ? List.of(HIDE) : spoilerOrHide(MARK_SPOILER);
            case POST -> place.novelId() == null || place.quotePost() ? List.of(HIDE) : spoilerOrHide(HIDE_UNTIL_CHAPTER);
            case MESSAGE -> List.of(HIDE);
            case MEMBER -> List.of(CLEAR_PROFILE);
            case CONVERSATION -> List.of();
        };

        return Stream.concat(own.stream(), Stream.of(WARN, DISMISS)).toList();
    }

    private List<ModerationMoveKind> spoilerOrHide(ModerationMoveKind spoilerMove) {
        return summary.reason() == ReportReason.SPOILER ? List.of(spoilerMove, HIDE) : List.of(HIDE, spoilerMove);
    }
}
