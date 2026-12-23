package com.novelrealm.module.social.follow;

/**
 * A member blocked or muted another, or lifted it, in the transaction under way: what each of them may read changed. A
 * mute changes it for {@code viewer} alone.
 */
public record MemberRestrictionEvent(long viewer, long member, boolean block) {}
