plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

android {
    namespace = "com.bilandesign.bilanpdf.tools"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["bilanpdfRequireNative"] =
            providers.gradleProperty("bilanpdfRequireNative").getOrElse("false")
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Reuse the Arabic font already bundled with the OCR module for watermarks
    // by copying just that file into generated assets (no repo duplicate).
    sourceSets["main"].assets.srcDir(
        layout.buildDirectory.dir("generated/watermarkAssets").get().asFile
    )
}

val copyWatermarkFont = tasks.register<Copy>("copyWatermarkFont") {
    from(rootProject.file("sdk/bilanpdf-ocr/src/main/assets/fonts/Amiri-Regular.ttf"))
    into(layout.buildDirectory.dir("generated/watermarkAssets/fonts"))
}

tasks.named("preBuild") {
    dependsOn(copyWatermarkFont)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
    }
}

dependencies {
    api(libs.kotlin.stdlib)
    implementation(project(":sdk:bilanpdf-core"))
    implementation(project(":sdk:bilanpdf-native"))
    implementation(libs.pdfium.android)
    implementation(libs.pdfbox.android)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
