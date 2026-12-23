import java.io.File

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

android {
    namespace = "com.bilandesgin.bilanpdf.nativebridge"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("rustLibs").get().asFile)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
    }
}

// Builds the Rust core only when a Rust toolchain and the NDK are present;
// the SDK stays usable without them (NativeText reports unavailable).
val rustProject = rootProject.file("native/bilanpdf-text")
val cargoCommand = providers.environmentVariable("CARGO")
    .orElse(providers.gradleProperty("cargoPath"))
    .getOrElse("cargo")
val ndkHome = providers.environmentVariable("ANDROID_NDK_HOME")
    .orElse(providers.environmentVariable("ANDROID_NDK_ROOT"))
    .orElse(providers.gradleProperty("ndkPath"))

val buildRust = tasks.register<Exec>("buildRust") {
    group = "build"
    description = "Cross-compiles the Rust text core for Android (skipped without toolchain)"
    workingDir = rustProject

    onlyIf {
        val ndk = ndkHome.orNull ?: return@onlyIf false
        if (!File(ndk).exists()) return@onlyIf false

        fun commandWorks(vararg command: String): Boolean = try {
            ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
                .waitFor() == 0
        } catch (_: Exception) {
            false
        }

        commandWorks(cargoCommand, "--version") &&
            commandWorks(cargoCommand, "ndk", "--version")
    }

    commandLine(
        cargoCommand,
        "ndk",
        "-t", "x86_64",
        "-t", "arm64-v8a",
        "-o", layout.buildDirectory.dir("rustLibs").get().asFile.absolutePath,
        "build",
        "--release"
    )
    environment("ANDROID_NDK_HOME", ndkHome.orNull ?: "")
}

tasks.named("preBuild") {
    dependsOn(buildRust)
}

dependencies {
    api(libs.kotlin.stdlib)
    androidTestImplementation(project(":sdk:bilanpdf-search"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
