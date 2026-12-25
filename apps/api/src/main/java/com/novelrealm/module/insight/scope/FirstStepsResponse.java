package com.novelrealm.module.insight.scope;

/** How far the members who joined in the period went; each step counts among the ones before. */
public record FirstStepsResponse(long joined, long opened, long finished, long readTwoDays, long keptNovel) {}
