plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(21)
    androidTarget()
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach {
        it.binaries.framework { baseName = "ComposeApp" }
    }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.12.2")
            implementation("org.jetbrains.compose.foundation:foundation:1.12.2")
            implementation("org.jetbrains.compose.material3:material3:1.9.0")
            implementation("io.ktor:ktor-client-core:" + providers.gradleProperty("ktorVersion").get())
            implementation("io.ktor:ktor-client-content-negotiation:" + providers.gradleProperty("ktorVersion").get())
            implementation("io.ktor:ktor-serialization-kotlinx-json:" + providers.gradleProperty("ktorVersion").get())
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("io.ktor:ktor-client-mock:" + providers.gradleProperty("ktorVersion").get())
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.13.0")
            implementation("io.ktor:ktor-client-okhttp:" + providers.gradleProperty("ktorVersion").get())
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:" + providers.gradleProperty("ktorVersion").get())
        }
    }
}

android {
    namespace = "com.givemeameal"
    compileSdk = 36
    sourceSets.getByName("debug").manifest.srcFile("src/androidDebug/AndroidManifest.xml")
    defaultConfig {
        applicationId = "com.givemeameal"
        minSdk = 26
        targetSdk = 36
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
