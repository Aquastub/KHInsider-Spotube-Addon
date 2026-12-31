import org.spotube.PluginAbility
import org.spotube.PluginCapability

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.zipline.gradle.plugin)
    alias(libs.plugins.spotube.gradle)
}

spotubePlugin {
    name = "KHInsider"
    version = "0.8.0"
    apiVersion = "0.3.0"
    description = "KHInsider game soundtrack metadata search and audio source for Spotube."
    author = "Aquastub"
    contact = "https://github.com/Aquastub/KHInsider-Spotube-Addon"
    repository = "https://github.com/Aquastub/KHInsider-Spotube-Addon"
    bugs = "https://github.com/Aquastub/KHInsider-Spotube-Addon/issues"
    license = "NOASSERTION"
    capabilities = listOf(PluginCapability.NETWORK_REQUESTS)
    abilities = listOf(PluginAbility.AUDIO, PluginAbility.METADATA)
}

kotlin {
    applyDefaultHierarchyTemplate()
    js {
        browser()
        binaries.executable()
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            api(libs.zipline.core)
            implementation(libs.spotube.plugin.interfaces)
            implementation(libs.semver)
        }
    }
}

zipline {
    mainFunction.set("com.aquastub.khinsider.main")
}
