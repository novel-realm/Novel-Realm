package com.novelrealm.module.moderation.decision;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.moderation.action.DoneActionProjection;
import com.novelrealm.module.moderation.action.FormerStateProjection;
import com.novelrealm.module.moderation.action.ModerationActionKind;
import com.novelrealm.module.moderation.action.ModerationActionResponse;
import com.novelrealm.module.moderation.action.ModerationLogService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** Acts on the account of a member, and writes it in the log. */
@Service
@Transactional
class MemberDecisionService {

    private final MemberSupervisionService members;
    private final MemberSuspensionService suspensions;
    private final UserDirectoryService directory;
    private final ModerationLogService log;

    MemberDecisionService(MemberSupervisionService members, MemberSuspensionService suspensions, UserDirectoryService directory,
            ModerationLogService log) {
        this.members = members;
        this.suspensions = suspensions;
        this.directory = directory;
        this.log = log;
    }

    /** The log shows the new pseudo alone: some members typed their password as the former one. */
    ModerationActionResponse rename(String admin, long memberId, String pseudo) {
        String former = members.rename(memberId, pseudo);
        String given = directory.requireCard(memberId).pseudo();

        return log.write(new DoneActionProjection(ModerationActionKind.RENAMED, memberId, directory.requireIdByEmail(admin), null,
                null, given, null, null, FormerStateProjection.NOTHING.renaming(former, given)));
    }

    /** The log says that the password was replaced, never by what. */
    TemporaryPasswordResponse resetPassword(String admin, long memberId) {
        String password = members.resetPassword(memberId);
        log.write(new DoneActionProjection(ModerationActionKind.RESET_PASSWORD, memberId, directory.requireIdByEmail(admin), null,
                null, null, null, null, FormerStateProjection.NOTHING));

        return new TemporaryPasswordResponse(password);
    }

    ModerationActionResponse suspend(String admin, long memberId, SuspendMemberRequest request) {
        Long former = suspensions.current(memberId).map(SuspensionResponse::id).orElse(null);
        long suspension = suspensions.suspend(memberId, request.reason(), request.length()).id();

        return log.write(new DoneActionProjection(ModerationActionKind.SUSPENDED, memberId, directory.requireIdByEmail(admin), null,
                request.reason(), null, suspension, request.words(), FormerStateProjection.NOTHING.suspendedBy(former)));
    }

    /**
     * Ends the suspension in force.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} when the member is not suspended
     */
    ModerationActionResponse lift(String admin, long memberId) {
        SuspensionResponse lifted = suspensions.lift(memberId).orElseThrow(() -> new ApiException(Platform.RESOURCE_NOT_FOUND));

        return log.write(new DoneActionProjection(ModerationActionKind.LIFTED_SUSPENSION, memberId,
                directory.requireIdByEmail(admin), null, lifted.reason(), null, null, null,
                FormerStateProjection.NOTHING.suspendedBy(lifted.id())));
    }

    void setTeam(long memberId, boolean team) {
        members.setTeam(memberId, team);
    }
}
