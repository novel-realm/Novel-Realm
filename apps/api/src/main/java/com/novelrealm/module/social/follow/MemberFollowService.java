package com.novelrealm.module.social.follow;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;
import com.novelrealm.module.social.member.MemberSummaryResponse.FollowAlerts;
import com.novelrealm.module.social.member.MemberSummaryResponse.MemberRelationStatus;
import com.novelrealm.module.social.member.ProfileOpenedEvent;

@Service
@Transactional
class MemberFollowService {

    private final CommunityPolicyService policy;
    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final ApplicationEventPublisher events;

    MemberFollowService(
            CommunityPolicyService policy,
            JdbcClient jdbc, SocialAccessService access, ApplicationEventPublisher events) {
        this.policy = policy;
        this.jdbc = jdbc;
        this.access = access;
        this.events = events;
    }

    MemberFollowResponse follow(String email, long member) {
        long viewer = access.viewer(email);
        access.lockOther(viewer, member);

        if (jdbc.sql("SELECT social_blocked(?, ?)").params(viewer, member).query(Boolean.class).single()) {
            throw SocialAccessService.unavailable();
        }

        var added = jdbc.sql("""
                INSERT INTO social_follow(follower_id, followed_id, status)
                SELECT ?, ?, CASE WHEN EXISTS (SELECT 1 FROM social_preference WHERE user_id = ? AND private_profile)
                              THEN 'REQUESTED' ELSE 'FOLLOWING' END
                ON CONFLICT (follower_id, followed_id) DO NOTHING RETURNING id, status, alerts
                """).params(viewer, member, member).query(Follow.class).optional();
        Follow follow = added.orElseGet(() -> find(viewer, member).orElseThrow());

        if (added.isPresent()) {
            policy.record(viewer, CommunityPolicyService.Action.FOLLOW);
            var kind = follow.status() == MemberRelationStatus.REQUESTED ? FollowNoticeKind.FOLLOW_REQUEST : FollowNoticeKind.NEW_FOLLOWER;
            events.publishEvent(new MemberFollowEvent(follow.id(), member, viewer, kind));
        }

        return new MemberFollowResponse(follow.status(), follow.status() == MemberRelationStatus.FOLLOWING ? follow.alerts() : null);
    }

    MemberFollowResponse updateAlerts(String email, long member, FollowAlerts alerts) {
        long viewer = access.viewer(email);
        access.lockOther(viewer, member);
        Follow previous = jdbc.sql("""
                UPDATE social_follow SET alerts = :alerts,
                    alerts_since = CASE WHEN alerts = :alerts THEN alerts_since ELSE clock_timestamp() END
                WHERE follower_id = :viewer AND followed_id = :member AND status = 'FOLLOWING'
                    AND NOT social_blocked(:viewer, :member)
                RETURNING id, status, old.alerts
                """).param("alerts", alerts.name()).param("viewer", viewer).param("member", member)
                .query(Follow.class).optional().orElseThrow(SocialAccessService::unavailable);

        if (previous.alerts() != alerts) {
            events.publishEvent(new MemberFollowEvent.AlertsChanged(previous.id()));
        }

        return new MemberFollowResponse(MemberRelationStatus.FOLLOWING, alerts);
    }

    void remove(String email, long member, boolean incoming) {
        long viewer = access.viewer(email);
        access.lockOther(viewer, member);

        find(incoming ? member : viewer, incoming ? viewer : member).ifPresent(follow -> {
            end(follow);
            policy.recordWithdrawal(viewer, CommunityPolicyService.Action.FOLLOW);
        });
    }

    private void end(Follow follow) {
        events.publishEvent(new MemberFollowEvent.Superseded(List.of(follow.id())));
        jdbc.sql("DELETE FROM social_follow WHERE id = ?").param(follow.id()).update();
    }

    void decide(String email, long requester, boolean accept) {
        long viewer = access.viewer(email);
        access.lockOther(viewer, requester);

        if (!accept) {
            find(requester, viewer).filter(follow -> follow.status() == MemberRelationStatus.REQUESTED).ifPresent(this::end);

            return;
        }

        policy.requireNotSuspended(viewer);
        var accepted = jdbc.sql("""
                UPDATE social_follow SET status = 'FOLLOWING', alerts = DEFAULT, alerts_since = DEFAULT
                WHERE follower_id = ? AND followed_id = ? AND status = 'REQUESTED' AND NOT social_blocked(?, ?)
                RETURNING id
                """).params(requester, viewer, viewer, requester).query(Long.class).optional();

        if (accepted.isPresent()) {
            events.publishEvent(new MemberFollowEvent.Superseded(List.of(accepted.get())));
            events.publishEvent(new MemberFollowEvent(accepted.get(), requester, viewer, FollowNoticeKind.FOLLOW_REQUEST_ACCEPTED));
        } else if (find(requester, viewer).filter(f -> f.status() == MemberRelationStatus.FOLLOWING).isEmpty()) {
            throw SocialAccessService.unavailable();
        }
    }

    /**
     * A profile that turns public accepts its pending requests, blocked members aside, in the same transaction. The
     * notices go out in the order of their recipients, the order in which the writers of several bells lock them.
     */
    @EventListener
    void profileOpened(ProfileOpenedEvent event) {
        long member = event.memberId();
        // Lock each recipient before the follow and its notification, in the same order as account deletion.
        var accepted = jdbc.sql("""
                WITH requests AS (
                    SELECT f.id FROM social_follow f JOIN users u ON u.id = f.follower_id
                    WHERE f.followed_id = :member AND f.status = 'REQUESTED'
                      AND u.deleted_at IS NULL AND NOT social_blocked(:member, u.id)
                    ORDER BY u.id FOR KEY SHARE OF u
                )
                UPDATE social_follow f SET status = 'FOLLOWING', alerts = DEFAULT, alerts_since = DEFAULT
                FROM requests WHERE f.id = requests.id
                RETURNING f.id, f.follower_id
                """).param("member", member).query((row, index) -> new MemberFollowEvent(row.getLong(1), row.getLong(2), member,
                        FollowNoticeKind.FOLLOW_REQUEST_ACCEPTED)).list();

        if (accepted.isEmpty()) {
            return;
        }

        events.publishEvent(new MemberFollowEvent.Superseded(accepted.stream().map(MemberFollowEvent::followId).toList()));
        accepted.stream().sorted(Comparator.comparingLong(MemberFollowEvent::recipientId)).forEach(events::publishEvent);
    }

    private Optional<Follow> find(long follower, long followed) {
        // Wait for fan-out's key share before looking up the receipts to withdraw.
        return jdbc.sql("SELECT id, status, alerts FROM social_follow WHERE follower_id = ? AND followed_id = ? FOR UPDATE")
                .params(follower, followed).query(Follow.class).optional();
    }

    private record Follow(long id, MemberRelationStatus status, FollowAlerts alerts) {}
}
