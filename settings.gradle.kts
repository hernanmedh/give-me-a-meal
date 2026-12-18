pluginManagement {
    plugins {
        id("org.springframework.boot") version providers.gradleProperty("springBootVersion").get()
        id("com.android.application") version providers.gradleProperty("androidVersion").get()
        id("org.jetbrains.kotlin.multiplatform") version providers.gradleProperty("kotlinVersion").get()
        id("org.jetbrains.kotlin.plugin.compose") version providers.gradleProperty("kotlinVersion").get()
        id("org.jetbrains.kotlin.plugin.serialization") version providers.gradleProperty("kotlinVersion").get()
        id("org.jetbrains.compose") version providers.gradleProperty("composeVersion").get()
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "givemeameal"
include(":backend")
if (!providers.gradleProperty("backendOnly").isPresent) {
    include(":mobile:composeApp")
}
