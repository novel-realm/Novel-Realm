/**
 * The HTTP conventions: error bodies, generic exception handler, page envelope, CORS, revalidation by ETag, the
 * characters refused in the text of every request, and the client of the calls to other services.
 */
@ApplicationModule(displayName = "Web", allowedDependencies = {})
@NullMarked
package com.novelrealm.platform.web;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
