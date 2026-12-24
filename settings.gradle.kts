rootProject.name = "dotwidget-engine"

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroupByRegex("com\\.google\\.testing.*")
                includeGroupByRegex("com\\.google\\.prefab.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroupByRegex("com\\.google\\.testing.*")
                includeGroupByRegex("com\\.google\\.prefab.*")
            }
        }
        mavenCentral()
    }
}

// The Android modules need the Android SDK. Without it (Linux CI, server builds) the
// Kotlin core and the Compose renderer still build and test on the JVM.
val androidSdkFound: Boolean = run {
    val localProps = file("local.properties")
    val fromLocal = localProps.exists() && localProps.readText().lines().any { it.trim().startsWith("sdk.dir=") }
    fromLocal || System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null
}
gradle.extra["androidSdkFound"] = androidSdkFound

include(":dotwidget-core")
project(":dotwidget-core").projectDir = file("kotlin/dotwidget-core")
include(":dotwidget-quickjs")
project(":dotwidget-quickjs").projectDir = file("kotlin/dotwidget-quickjs")
include(":dotwidget-compose")
project(":dotwidget-compose").projectDir = file("kotlin/dotwidget-compose")

if (androidSdkFound) {
    include(":dotwidget-glance")
    project(":dotwidget-glance").projectDir = file("android/dotwidget-glance")
    include(":demo-android")
    project(":demo-android").projectDir = file("android/demo")
} else {
    logger.lifecycle("dotwidget: no Android SDK found, skipping :dotwidget-glance and :demo-android (set sdk.dir in local.properties or ANDROID_HOME)")
}
