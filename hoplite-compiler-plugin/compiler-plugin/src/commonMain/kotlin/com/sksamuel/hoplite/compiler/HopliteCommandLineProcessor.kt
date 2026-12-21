package com.sksamuel.hoplite.compiler

import org.jetbrains.kotlin.compiler.plugin.AbstractCliOption
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.devkit.DevKitCLP
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey

object HopliteOptions {
    /**
     * Generate a factory for every supported data class in the module, not only those reachable from a class
     * annotated with `@HopliteConfig`. Used to run Hoplite's own tests through the generated code.
     */
    const val ALL_DATA_CLASSES = "allDataClasses"
    val ALL_DATA_CLASSES_KEY = CompilerConfigurationKey<Boolean>(ALL_DATA_CLASSES)
}

@Suppress("unused") // Used via reflection.
class HopliteCommandLineProcessor : DevKitCLP {
    override fun processOption(option: AbstractCliOption, value: String, configuration: CompilerConfiguration) {
        when (option.optionName) {
            HopliteOptions.ALL_DATA_CLASSES ->
                configuration.put(HopliteOptions.ALL_DATA_CLASSES_KEY, value.toBoolean())
            else -> error("Unexpected config option: '${option.optionName}'")
        }
    }

    // The compiler matches option values to options by identity, so the same instances must be returned each time.
    override val pluginOptions: Collection<CliOption> =
        listOf(
            CliOption(
                optionName = HopliteOptions.ALL_DATA_CLASSES,
                valueDescription = "<true|false>",
                description = "Generate a factory for every supported data class in the module",
                required = false,
            )
        )
}
