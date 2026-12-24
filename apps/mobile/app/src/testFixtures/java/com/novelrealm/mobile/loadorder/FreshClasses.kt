package com.novelrealm.mobile.loadorder

import java.io.File
import java.net.URLClassLoader

/** A loader where no class of the app has loaded yet, so that a test chooses which one loads first. */
fun freshClasses(): ClassLoader {
    val places = System.getProperty("java.class.path").orEmpty().split(File.pathSeparator)

    return URLClassLoader(places.map { File(it).toURI().toURL() }.toTypedArray(),
        ClassLoader.getSystemClassLoader().parent)
}
