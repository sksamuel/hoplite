import org.jetbrains.kotlin.compiler.plugin.devkit.DevKitSettingsExtension

plugins { id("devkit") }

// configured by type rather than through the `pluginDevKit { }` accessor, which is not generated for a precompiled
// settings script plugin
extensions.configure<DevKitSettingsExtension> {
    createVersionCatalogFrom("..")
}
