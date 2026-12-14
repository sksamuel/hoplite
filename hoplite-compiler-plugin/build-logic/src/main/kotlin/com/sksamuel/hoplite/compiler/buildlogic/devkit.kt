package com.sksamuel.hoplite.compiler.buildlogic

import org.jetbrains.kotlin.compiler.plugin.devkit.DevKitPropertiesDsl

/**
 * The Kotlin compiler versions the plugin is compiled for. The DevKit builds one variant per version into a single
 * jar and picks the matching one at compile time, so supporting another compiler is a matter of adding it here
 * (and adding `expect`/`actual` shims where the compiler API differs).
 */
fun DevKitPropertiesDsl<*>.config() {
    // the Kotlin version hoplite itself builds with. The DevKit also builds for the Kotlin version of this build
    // (`kotlin` in gradle/libs.versions.toml).
    testAgainst("2.2.21")
    pluginPackage.set("com.sksamuel.hoplite.compiler")
}
