package com.novelrealm.module.social.member;

import java.sql.ResultSet;
import java.sql.SQLException;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** The relationship and the viewer's mute preference accompany the member's identity on every list. */
public record MemberSummaryResponse(long id, String pseudo, @Nullable String avatarUrl, @Nullable String bio,
        MemberRelationStatus relation, boolean followsYou, boolean privateProfile,
        @Schema(defaultValue = "false") boolean muted,
        @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Nullable FollowAlerts alerts) {

    public enum MemberRelationStatus { SELF, NONE, REQUESTED, FOLLOWING }

    @Schema(description = "The viewer's bell level for a member they follow.")
    public enum FollowAlerts { POSTS, POSTS_AND_REPLIES, REVIEWS, OFF }

    public static MemberSummaryResponse from(ResultSet row) throws SQLException {
        var relation = MemberRelationStatus.valueOf(row.getString("relation"));

        return new MemberSummaryResponse(row.getLong("id"), row.getString("pseudo"), row.getString("avatar_url"),
                row.getString("bio"), relation, row.getBoolean("follows_you"), row.getBoolean("private_profile"),
                row.getBoolean("muted"), relation == MemberRelationStatus.FOLLOWING ? FollowAlerts.valueOf(row.getString("alerts")) : null);
    }
}
