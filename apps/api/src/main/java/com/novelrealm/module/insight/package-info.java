/**
 * The figures of the admin space: who reads what, from which source, who stays, who writes and which version of the app
 * they run. The module writes no table: it reads in SQL the {@code insight_*} views over the tables of the others.
 */
@ApplicationModule(
    displayName = "Insight",
    allowedDependencies = {
        "module.account :: admin",
        "module.account :: supervision",
        "module.catalog :: extension",
        "module.release",
        "platform.web"
    })
@NullMarked
package com.novelrealm.module.insight;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
