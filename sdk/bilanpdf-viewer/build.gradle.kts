plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

android {
    namespace = "com.bilandesgin.bilanpdf.viewer"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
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
    api(project(":sdk:bilanpdf-core"))
    // BilanPdfPageView is a RecyclerView, so the type is part of this module's
    // public API and must be visible to consumers (for example bilanpdf-compose).
    api(libs.recyclerview)

    testImplementation(libs.junit)
    androidTestImplementation(project(":sdk:bilanpdf-engine-pdfium"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
