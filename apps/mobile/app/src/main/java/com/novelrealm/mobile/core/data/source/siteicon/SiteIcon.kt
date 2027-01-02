package com.novelrealm.mobile.core.data.source.siteicon

/** The logo of a source, as a row asks Coil to draw it: a file of the app, or a picture its repository gives. */
interface SiteIcon

/** A logo at an address of a repository, which Coil downloads and keeps as any other picture. */
data class LinkedIcon(val url: String) : SiteIcon
