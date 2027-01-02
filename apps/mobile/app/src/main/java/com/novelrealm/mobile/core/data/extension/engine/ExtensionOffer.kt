package com.novelrealm.mobile.core.data.extension.engine

import com.novelrealm.mobile.core.data.source.definition.ContentRating
import kotlinx.serialization.Serializable

/**
 * An extension as the list of its repository gives it: its [id] there, the address of its [code] and of its [icon], its
 * [language] as an ISO 639 code, or `all`. [personal] marks one that reads a server of the reader, whose novels stay
 * private; [site] is then unknown. A list that says no [rating] offers a safe source, as in Mihon.
 */
@Serializable
data class ExtensionOffer(
    val id: String,
    val title: String,
    val language: String,
    val version: String,
    val code: String,
    val icon: String? = null,
    val site: String? = null,
    val personal: Boolean = false,
    val rating: ContentRating = ContentRating.SAFE,
)
