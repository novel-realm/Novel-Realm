/**
 * The moderation of the community: the reports as cases, what the team decides on them, the accounts it acts on, and the
 * log of what it did, which each decision can be undone from. The module changes nothing itself: the module that owns a
 * message or an account does.
 */
@ApplicationModule(
    displayName = "Moderation",
    allowedDependencies = {
        "module.account :: admin",
        "module.account :: directory",
        "module.account :: supervision",
        "module.discussion :: takedown",
        "module.messaging :: takedown",
        "module.passage :: takedown",
        "module.review",
        "module.social :: takedown",
        "platform.mail",
        "platform.web"
    })
@NullMarked
package com.novelrealm.module.moderation;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
