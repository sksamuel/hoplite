import com.sksamuel.hoplite.compiler.buildlogic.config

plugins {
    kotlin("compiler.plugin.devkit.gradle-plugin")
}

pluginDevKit {
    config()
    compilerPlugin("compiler-plugin")
}
