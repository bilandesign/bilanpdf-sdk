plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}

android {
    namespace = "com.bilandesgin.bilanpdf.compose"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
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
    api(project(":sdk:bilanpdf-viewer"))
    api(project(":sdk:bilanpdf-tools"))
    api(project(":sdk:bilanpdf-search"))
    api(project(":sdk:bilanpdf-storage"))
    api(project(":sdk:bilanpdf-ocr"))
    api(project(":sdk:bilanpdf-signatures"))
    api(project(":sdk:bilanpdf-export"))
    api(project(":sdk:bilanpdf-annotations"))
    implementation(libs.kotlinx.coroutines.android)
    api(libs.lifecycle.runtime.compose)
    api(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.runtime)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(project(":sdk:bilanpdf-engine-pdfium"))
    androidTestImplementation(libs.pdfbox.android)
    androidTestImplementation(libs.bouncycastle.bcprov)
    androidTestImplementation(libs.bouncycastle.bcpkix)
    androidTestImplementation(libs.sqlite.bundled)
    androidTestImplementation(libs.room.testing)

    debugImplementation(libs.compose.ui.test.manifest)
}
