@ApplicationModule(displayName = "Social", allowedDependencies = {"module.account :: directory", "module.account :: admin", "module.passage :: quote",
        "module.passage :: quotecard", "module.review", "module.discussion :: mention", "module.discussion :: message",
        "module.discussion :: thread", "module.discussion :: feedback", "module.discussion :: reaction",
        "module.discussion :: vote",
        "module.catalog :: chapter", "module.catalog :: locator", "module.catalog :: merge", "module.sync :: change",
        "platform.web", "platform.stream",
        "platform.storage"})
@NullMarked
package com.novelrealm.module.social;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
