rootProject.name = "dotspec"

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

include(":dotspec-core")
project(":dotspec-core").projectDir = file("kotlin/dotspec-core")
include(":dotspec-quickjs")
project(":dotspec-quickjs").projectDir = file("kotlin/dotspec-quickjs")
include(":dotspec-compose")
project(":dotspec-compose").projectDir = file("kotlin/dotspec-compose")

if (androidSdkFound) {
    include(":dotspec-glance")
    project(":dotspec-glance").projectDir = file("android/dotspec-glance")
    include(":demo-android")
    project(":demo-android").projectDir = file("android/demo")
} else {
    logger.lifecycle("dotspec: no Android SDK found, skipping :dotspec-glance and :demo-android (set sdk.dir in local.properties or ANDROID_HOME)")
}
