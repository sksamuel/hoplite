plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    id("devkit.gradle")
}

gradlePlugin {
    plugins {
        create("HoplitePlugin") {
            id = "com.sksamuel.hoplite.compiler"
            displayName = "Hoplite compiler plugin"
            description = "Generates reflection-free data class factories for Hoplite config classes"
            implementationClass = "com.sksamuel.hoplite.compiler.gradle.HopliteSupportPlugin"
        }
    }
}
