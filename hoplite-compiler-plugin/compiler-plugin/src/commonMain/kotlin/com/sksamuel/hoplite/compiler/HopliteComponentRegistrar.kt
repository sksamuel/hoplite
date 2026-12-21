package com.sksamuel.hoplite.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.devkit.DevKitComponentRegistrar
import org.jetbrains.kotlin.config.CompilerConfiguration

class HopliteComponentRegistrar : DevKitComponentRegistrar {
    override fun CompilerPluginRegistrar.ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        val allDataClasses = configuration.get(HopliteOptions.ALL_DATA_CLASSES_KEY) ?: false
        IrGenerationExtension.registerExtension(HopliteIrGenerationExtension(allDataClasses))
    }
}
