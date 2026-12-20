plugins {
    alias(libs.plugins.kotlin.multiplatform)
    `maven-publish`
}

val androidSdkFound = gradle.extra["androidSdkFound"] as Boolean
if (androidSdkFound) {
    // Android needs QuickJS's Android build (its own native libraries), not the JVM one, so this
    // module has a real Android target. The plugin is on the classpath only with the SDK.
    apply(plugin = "com.android.library")
    extensions.getByName("android").withGroovyBuilder {
        setProperty("namespace", "io.github.ajeshab.dotspec.quickjs")
        setProperty("compileSdk", 36)
        "defaultConfig" { setProperty("minSdk", 26) }
        "compileOptions" {
            setProperty("sourceCompatibility", JavaVersion.VERSION_17)
            setProperty("targetCompatibility", JavaVersion.VERSION_17)
        }
    }
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    if (androidSdkFound) {
        androidTarget {
            compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
            publishLibraryVariants("release")
        }
    }
    // No iOS targets: iPhone apps run widgets in JavaScriptCore (DotSpecKit's JSWidgetSession),
    // and quickjs-kt's iOS klibs don't resolve with this Kotlin version.

    sourceSets {
        commonMain.dependencies {
            api(project(":dotspec-core"))
            implementation(libs.quickjs.kt)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        all { languageSettings.optIn("kotlin.time.ExperimentalTime") }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("dotspec.samples", rootProject.file("samples").absolutePath)
    systemProperty("dotspec.conformance", rootProject.file("conformance").absolutePath)
}
