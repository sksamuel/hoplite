plugins {
   id("kotlin-conventions")
   id("publishing-conventions")
   id("com.sksamuel.hoplite.compiler") apply false
}

dependencies {
   api(libs.kotlin.reflect)
   testImplementation(libs.postgresql)
   api(libs.coroutines.core)
   api(libs.coroutines.jdk8)
   testImplementation(libs.testcontainers.base)
   testImplementation(libs.testcontainers.postgresql)
}

// `./gradlew :hoplite-core:test -PhopliteCodegen` compiles the data classes of this module (tests included) with
// the Hoplite compiler plugin, so the whole test suite binds through generated factories instead of reflection.
if (providers.gradleProperty("hopliteCodegen").isPresent) {
   apply(plugin = "com.sksamuel.hoplite.compiler")
   extensions.configure<com.sksamuel.hoplite.compiler.gradle.HopliteExtension> { allDataClasses.set(true) }
}
