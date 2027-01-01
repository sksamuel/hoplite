package com.sksamuel.hoplite.codegen

/**
 * Marks a root configuration class for the Hoplite compiler plugin.
 *
 * When the plugin is applied, it generates a [DataClassFactory] for the annotated data class and for every
 * data class reachable from its constructor parameters (declared in the same module), so that Hoplite can
 * bind them without Kotlin reflection. Without the plugin the annotation has no effect, and classes without a
 * generated factory are bound by reflection as before.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class HopliteConfig
