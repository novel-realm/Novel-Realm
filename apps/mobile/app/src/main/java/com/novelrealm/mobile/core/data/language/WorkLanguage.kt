package com.novelrealm.mobile.core.data.language

import com.novelrealm.client.model.NovelRefResponse
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages

/** The language the work is written in, null when its source publishes in several and does not say which. */
val NovelRefResponse.writtenIn: String? get() = language.takeUnless { it == SourceLanguages.MULTI }
