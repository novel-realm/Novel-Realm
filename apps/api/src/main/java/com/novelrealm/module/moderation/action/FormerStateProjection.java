package com.novelrealm.module.moderation.action;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.social.takedown.PostAnchorProjection;

/**
 * What an action replaced, for an undo to put back.
 *
 * @param reports      the reports it settled
 * @param hid          whether it hid the message, which its author may have withdrawn before
 * @param marked       whether it marked the comment of a passage as a spoiler
 * @param suspensionId the suspension that was in force
 */
public record FormerStateProjection(List<Long> reports, boolean hid, boolean marked, @Nullable PostAnchorProjection anchor,
        @Nullable ClearedProfileProjection profile, @Nullable RenamingProjection renaming, @Nullable Long suspensionId) {

    /** The start of every state: nothing replaced. */
    public static final FormerStateProjection NOTHING =
            new FormerStateProjection(List.of(), false, false, null, null, null, null);

    public FormerStateProjection settling(List<Long> settled) {
        return new FormerStateProjection(settled, hid, marked, anchor, profile, renaming, suspensionId);
    }

    public FormerStateProjection hiding(boolean changed) {
        return new FormerStateProjection(reports, changed, marked, anchor, profile, renaming, suspensionId);
    }

    public FormerStateProjection marking(boolean changed) {
        return new FormerStateProjection(reports, hid, changed, anchor, profile, renaming, suspensionId);
    }

    public FormerStateProjection anchoredOn(PostAnchorProjection former) {
        return new FormerStateProjection(reports, hid, marked, former, profile, renaming, suspensionId);
    }

    public FormerStateProjection clearing(ClearedProfileProjection former) {
        return new FormerStateProjection(reports, hid, marked, anchor, former, renaming, suspensionId);
    }

    public FormerStateProjection renaming(String former, String given) {
        return new FormerStateProjection(reports, hid, marked, anchor, profile, new RenamingProjection(former, given), suspensionId);
    }

    public FormerStateProjection suspendedBy(@Nullable Long former) {
        return new FormerStateProjection(reports, hid, marked, anchor, profile, renaming, former);
    }

    /** {@code given} tells whether the member has chosen another pseudo since. */
    public record RenamingProjection(String former, String given) {}
}
