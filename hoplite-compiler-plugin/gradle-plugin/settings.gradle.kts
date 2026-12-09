pluginManagement {
    includeBuild("../build-logic-settings") { name = "hoplite-plugin-build-logic-settings" }
    includeBuild("../build-logic") { name = "hoplite-plugin-build-logic" }
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://packages.jetbrains.team/maven/p/compiler-plugin-dev-kit/eap")
    }
}

plugins { id("devkit-included") }

rootProject.name = "gradle-plugin"
