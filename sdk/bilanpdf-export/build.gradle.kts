plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

android {
    namespace = "com.bilandesgin.bilanpdf.export"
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
    implementation(project(":sdk:bilanpdf-tools"))
    implementation(project(":sdk:bilanpdf-annotations"))

    androidTestImplementation(project(":sdk:bilanpdf-engine-pdfium"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.pdfbox.android)
    testImplementation(libs.junit)
}
