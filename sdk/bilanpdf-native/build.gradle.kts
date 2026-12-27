import java.io.File

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

// When true (CI and release bundles), a missing Rust/NDK/cargo-ndk toolchain or
// missing Android .so output fails the build instead of silently shipping the
// module without its native library.
val requireNative = providers.gradleProperty("bilanpdfRequireNative")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)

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
        testInstrumentationRunnerArguments["bilanpdfRequireNative"] = requireNative.toString()
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("rustLibs").get().asFile)
    // Reuse the existing Arabic PDF fixture instead of duplicating the binary.
    sourceSets["androidTest"].assets.srcDir(
        rootProject.file("sdk/bilanpdf-search/src/androidTest/assets")
    )
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
    }
}

val rustProject = rootProject.file("native/bilanpdf-text")
val cargoCommand = providers.environmentVariable("CARGO")
    .orElse(providers.gradleProperty("cargoPath"))
    .getOrElse("cargo")
val ndkHome = providers.environmentVariable("ANDROID_NDK_HOME")
    .orElse(providers.environmentVariable("ANDROID_NDK_ROOT"))
    .orElse(providers.gradleProperty("ndkPath"))

fun commandWorks(vararg command: String): Boolean = try {
    ProcessBuilder(*command)
        .redirectErrorStream(true)
        .start()
        .waitFor() == 0
} catch (_: Exception) {
    false
}

fun nativeToolchainProblems(): List<String> {
    val problems = mutableListOf<String>()
    val ndk = ndkHome.orNull
    if (ndk.isNullOrBlank()) {
        problems += "ANDROID_NDK_HOME / ANDROID_NDK_ROOT / -PndkPath is not set"
    } else if (!File(ndk).isDirectory) {
        problems += "NDK directory does not exist: $ndk"
    }
    if (!commandWorks(cargoCommand, "--version")) {
        problems += "cargo is not available: $cargoCommand"
    } else if (!commandWorks(cargoCommand, "ndk", "--version")) {
        problems += "cargo-ndk is not installed"
    }
    return problems
}

val rustLibsDir = layout.buildDirectory.dir("rustLibs")

// Fails fast with an actionable message when the native build is mandatory
// (-PbilanpdfRequireNative=true) but Rust, cargo-ndk or the NDK is missing.
val verifyNativeToolchain = tasks.register("verifyNativeToolchain") {
    group = "verification"
    description = "Verifies the Rust/NDK toolchain when -PbilanpdfRequireNative=true"
    onlyIf { requireNative }
    doLast {
        val problems = nativeToolchainProblems()
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Rust native build is required (-PbilanpdfRequireNative=true) but: " +
                    problems.joinToString("; ")
            )
        }
    }
}

// The Rust core is built when a Rust toolchain and the NDK are present so the
// SDK stays usable without them in local development (NativeText reports
// unavailable). CI and release bundles pass -PbilanpdfRequireNative=true.
val buildRust = tasks.register<Exec>("buildRust") {
    group = "build"
    description = "Cross-compiles the Rust text core for Android (arm64-v8a, x86_64)"
    workingDir = rustProject
    dependsOn(verifyNativeToolchain)

    onlyIf {
        val problems = nativeToolchainProblems()
        if (problems.isNotEmpty()) {
            logger.info("Skipping Rust native build: ${problems.joinToString("; ")}")
        }
        problems.isEmpty()
    }

    commandLine(
        cargoCommand,
        "ndk",
        "-t", "arm64-v8a",
        "-t", "x86_64",
        "-o", rustLibsDir.get().asFile.absolutePath,
        "build",
        "--release"
    )
    environment("ANDROID_NDK_HOME", ndkHome.orNull ?: "")

    doLast {
        val missing = listOf("arm64-v8a", "x86_64").filter { abi ->
            val library = rustLibsDir.get().asFile.resolve("$abi/libbilanpdf_text.so")
            !library.isFile || library.length() == 0L
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Rust native build finished without libbilanpdf_text.so for: " +
                    missing.joinToString(", ")
            )
        }
    }
}

tasks.named("preBuild") {
    dependsOn(buildRust)
}

dependencies {
    api(libs.kotlin.stdlib)
    // Surgical redaction uses PdfiumCore only to own PDFium's lifecycle and
    // shared monitor; the heavy PDFium binaries already ship via the engine.
    implementation(libs.pdfium.android)
    androidTestImplementation(project(":sdk:bilanpdf-search"))
    androidTestImplementation(libs.pdfium.android)
    androidTestImplementation(libs.pdfbox.android)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
