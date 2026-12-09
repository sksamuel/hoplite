package com.sksamuel.hoplite.compiler.gradle

import com.sksamuel.hoplite.compiler.PluginInfo
import org.gradle.api.Project
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.compiler.plugin.devkit.DevKitSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption

open class HopliteExtension(objects: ObjectFactory) {
    /**
     * Generate a factory for every supported data class in the module, rather than only for the classes
     * reachable from one annotated with `@HopliteConfig`.
     */
    val allDataClasses: Property<Boolean> = objects.property(Boolean::class.java).convention(false)
}

/**
 * Adds the Hoplite compiler plugin to every Kotlin compilation of the project it is applied to.
 * The runtime side lives in hoplite-core, which the project already depends on, so no companion library is added.
 */
@Suppress("unused") // Used via reflection.
class HopliteSupportPlugin : DevKitSupportPlugin(PluginInfo.PLUGIN_INFO) {
    override fun apply(target: Project) {
        target.extensions.create("hoplite", HopliteExtension::class.java)
    }

    override fun Project.shouldAddRuntimeDependency() = false

    override fun Project.applyToCompilation(
        kotlinCompilation: KotlinCompilation<*>
    ): Provider<List<SubpluginOption>> {
        val extension = extensions.getByType(HopliteExtension::class.java)
        return extension.allDataClasses.map { listOf(SubpluginOption("allDataClasses", it.toString())) }
    }
}
