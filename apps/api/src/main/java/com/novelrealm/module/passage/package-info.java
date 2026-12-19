/** Passage annotations: passage comments, passage reactions and quotes. */
@ApplicationModule(
    displayName = "Passage",
    allowedDependencies = {
        "module.discussion :: message",
        "module.discussion :: feedback",
        "module.discussion :: mention",
        "module.discussion :: reaction",
        "module.discussion :: vote",
        "module.discussion :: live",
        "module.account :: directory",
        "module.catalog :: novel",
        "module.catalog :: chapter",
        "module.catalog :: locator",
        "platform.web",
        "platform.storage"
    })
@NullMarked
package com.novelrealm.module.passage;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
