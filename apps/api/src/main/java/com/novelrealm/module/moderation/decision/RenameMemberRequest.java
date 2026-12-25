package com.novelrealm.module.moderation.decision;

import jakarta.validation.constraints.NotBlank;

/** The pseudo the team gives a member. */
record RenameMemberRequest(@NotBlank(message = "{PSEUDO_REQUIRED}") String pseudo) {}
