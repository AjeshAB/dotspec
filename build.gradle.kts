// Root build. Plugins are declared once here (apply false) so every module shares one
// Kotlin Gradle plugin classloader. The Android Gradle plugin is only put on the classpath
// when the Android SDK is present (see settings.gradle.kts).
buildscript {
    val androidSdkFound = gradle.extra["androidSdkFound"] as Boolean
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        if (androidSdkFound) {
            classpath("com.android.tools.build:gradle:${libs.versions.agp.get()}")
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}

allprojects {
    group = "io.github.ajeshab.dotwidget"
    version = providers.gradleProperty("dotwidget.version").get()
}
