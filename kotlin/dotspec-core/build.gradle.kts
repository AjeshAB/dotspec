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
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(libs.json.schema.validator)
        }
        all {
            languageSettings.optIn("kotlinx.serialization.ExperimentalSerializationApi")
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
    }
}

// Writes schema/dotspec.v3.schema.json (the newest version) from the Kotlin types.
// schema/dotspec.v1 and v2 schema files are frozen: a version never changes after release.
val generateJsonSchema by tasks.registering(JavaExec::class) {
    group = "dotspec"
    description = "Generate the DotSpec JSON schema from the Kotlin types"
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    dependsOn(jvmMain.compileTaskProvider)
    classpath(jvmMain.output.allOutputs, jvmMain.runtimeDependencyFiles)
    mainClass.set("io.github.ajeshab.dotspec.schema.GenerateSchemaKt")
    args(rootProject.file("schema/dotspec.v3.schema.json").absolutePath)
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
    systemProperty("dotspec.schema", rootProject.file("schema/dotspec.v3.schema.json").absolutePath)
    systemProperty("dotspec.schema.v1", rootProject.file("schema/dotspec.v1.schema.json").absolutePath)
}
