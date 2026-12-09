// Standalone build for the Hoplite Kotlin compiler plugin, based on the `devkit` branch of
// https://github.com/Kotlin/compiler-plugin-template (Kotlin compiler-plugin-dev-kit).
// The main hoplite build pulls this in with includeBuild("hoplite-compiler-plugin").
pluginManagement {
    includeBuild("./build-logic-settings") { name = "hoplite-plugin-build-logic-settings" }
    // named, as "build-logic" would clash with a consuming build that has an included build of the same name
    includeBuild("./build-logic") { name = "hoplite-plugin-build-logic" }
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://packages.jetbrains.team/maven/p/compiler-plugin-dev-kit/eap")
    }
}

plugins { id("devkit") }

extensions.configure<org.jetbrains.kotlin.compiler.plugin.devkit.DevKitSettingsExtension> {
    includeBuildWithChecks("gradle-plugin")
}

rootProject.name = "hoplite-compiler-plugin"

include("compiler-plugin")

includeBuild(".")
