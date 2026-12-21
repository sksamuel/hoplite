plugins {
   id("kotlin-conventions")
   id("com.sksamuel.hoplite.compiler")
}

// Tests for the Hoplite compiler plugin: config classes here are compiled with the plugin applied, and each test
// binds them through both the generated factories and reflection.
dependencies {
   testImplementation(projects.hopliteCore)
}
