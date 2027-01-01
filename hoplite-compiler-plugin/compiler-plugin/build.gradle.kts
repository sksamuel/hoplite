plugins {
    id("devkit.compiler")
}

pluginDevKit {
    componentRegistrar = "com.sksamuel.hoplite.compiler.HopliteComponentRegistrar"
    commandLineProcessor = "com.sksamuel.hoplite.compiler.HopliteCommandLineProcessor"
}
