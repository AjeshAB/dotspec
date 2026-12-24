plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    `maven-publish`
}

val androidSdkFound = gradle.extra["androidSdkFound"] as Boolean
if (androidSdkFound) {
    // The Android Gradle plugin is on the root build classpath only when the SDK is present,
    // so configure it without compile-time references to its classes.
    apply(plugin = "com.android.library")
    extensions.getByName("android").withGroovyBuilder {
        setProperty("namespace", "io.github.ajeshab.dotwidget.compose")
        setProperty("compileSdk", 36)
        "defaultConfig" { setProperty("minSdk", 26) }
        "compileOptions" {
            setProperty("sourceCompatibility", JavaVersion.VERSION_17)
            setProperty("targetCompatibility", JavaVersion.VERSION_17)
        }
    }
}

kotlin {
    // Desktop JVM: renders golden PNGs of every sample in CI, no device needed.
    jvm("desktop") {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    if (androidSdkFound) {
        androidTarget {
            compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
        }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":dotwidget-core"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(compose.desktop.currentOs)
                implementation(project(":dotwidget-quickjs"))
            }
        }
        all { languageSettings.optIn("kotlin.time.ExperimentalTime") }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("dotwidget.samples", rootProject.file("samples").absolutePath)
    systemProperty("dotwidget.goldens", layout.buildDirectory.dir("goldens").get().asFile.absolutePath)
}
