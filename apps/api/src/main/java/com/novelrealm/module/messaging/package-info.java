@ApplicationModule(displayName = "Messaging", allowedDependencies = {"module.account :: directory", "module.account :: admin",
        "module.catalog :: novel", "module.catalog :: chapter", "module.catalog :: locator",
        "module.discussion :: message", "module.passage :: quote",
        "module.passage :: quotecard", "module.social :: feed", "module.social :: follow",
        "platform.stream", "platform.web"})
@NullMarked
package com.novelrealm.module.messaging;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
