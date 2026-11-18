import com.sksamuel.hoplite.compiler.buildlogic.config

plugins {
    kotlin("compiler.plugin.devkit.compiler-plugin")
}

pluginDevKit { config() }