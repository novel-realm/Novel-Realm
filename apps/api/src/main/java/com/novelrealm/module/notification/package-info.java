/**
 * The notification bell, fed by the events of the discussion, the devices of the users, and the push that rings them.
 */
@ApplicationModule(
    displayName = "Notification",
    allowedDependencies = {
        "module.discussion :: message",
        "module.review",
        "module.social :: follow",
        "module.social :: feed",
        "module.messaging :: delivery",
        "module.account :: directory",
        "module.catalog :: novel",
        "module.catalog :: chapter",
        "module.catalog :: locator",
        "module.catalog :: merge",
        "module.sync :: change",
        "platform.web",
        "platform.stream"
    })
@NullMarked
package com.novelrealm.module.notification;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
