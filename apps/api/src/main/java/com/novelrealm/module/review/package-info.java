/** Reviews and ratings of novels. */
@ApplicationModule(
    displayName = "Review",
    allowedDependencies = {
        "module.account :: directory",
        "module.catalog :: novel",
        "module.catalog :: merge",
        "platform.web",
        "platform.stream"
    })
@NullMarked
package com.novelrealm.module.review;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
