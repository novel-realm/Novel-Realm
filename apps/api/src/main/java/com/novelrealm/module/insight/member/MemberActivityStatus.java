package com.novelrealm.module.insight.member;

/**
 * Where a member stands today: suspended first, else new for 7 days after joining, else active when seen in the last 7
 * days, paused when seen in the last 21, gone after that.
 */
enum MemberActivityStatus { SUSPENDED, NEW, ACTIVE, PAUSED, GONE }
