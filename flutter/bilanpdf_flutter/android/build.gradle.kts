group = "com.bilandesgin.bilanpdf_flutter"
version = "1.0-SNAPSHOT"

buildscript {
    val kotlinVersion = "2.4.20"
    repositories {
        google()
        mavenCentral()
    }

    dependencies {
        classpath("com.android.tools.build:gradle:9.3.1")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlinVersion")
    }
}

allprojects {
    repositories {
        google()
        mavenCentral()
        // BilanPDF SDK artifacts are published locally until Maven Central is ready.
        mavenLocal()
    }
}

plugins {
    id("com.android.library")
}

android {
    namespace = "com.bilandesgin.bilanpdf_flutter"

    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin")
        }
        getByName("test") {
            java.srcDirs("src/test/kotlin")
        }
    }

    defaultConfig {
        minSdk = 24
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.useJUnitPlatform()

                it.outputs.upToDateWhen { false }

                it.testLogging {
                    events("passed", "skipped", "failed", "standardOut", "standardError")
                    showStandardStreams = true
                }
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("io.github.bilandesign:bilanpdf-core:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-viewer:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-search:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-tools:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-signatures:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-storage:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-ocr:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-export:0.1.0-SNAPSHOT")
    implementation("io.github.bilandesign:bilanpdf-annotations:0.1.0-SNAPSHOT")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("org.jetbrains.kotlin:kotlin-test")
}
