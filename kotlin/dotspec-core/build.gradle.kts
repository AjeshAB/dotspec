plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    `maven-publish`
}

kotlin {
    // jvm() serves servers, tools and Android (Android consumes the JVM variant).
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.datetime)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        all {
            languageSettings.optIn("kotlinx.serialization.ExperimentalSerializationApi")
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
    }
}

// Writes android/dotspec-glance/src/main/res/drawable/dotspec_icon_*.xml from IconPaths.kt.
val generateAndroidIcons by tasks.registering(JavaExec::class) {
    group = "dotspec"
    description = "Generate Android vector drawables for the bundled icon set"
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("io.github.ajeshab.dotspec.schema.GenerateAndroidIconsKt")
    args(rootProject.file("android/dotspec-glance/src/main/res/drawable").absolutePath)
}

tasks.withType<Test>().configureEach {
    // Tests read the shared corpus from the repo root.
    systemProperty("dotspec.samples", rootProject.file("samples").absolutePath)
    systemProperty("dotspec.conformance", rootProject.file("conformance").absolutePath)
}
