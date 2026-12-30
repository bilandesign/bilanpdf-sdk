pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android is published on JitPack; only the OCR module uses it.
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "BilanPDF"

include(":sdk:bilanpdf-core")
include(":sdk:bilanpdf-engine-pdfium")
include(":sdk:bilanpdf-engine-androidpdfrenderer")
include(":sdk:bilanpdf-storage")
include(":sdk:bilanpdf-duplicates")
include(":sdk:bilanpdf-search")
include(":sdk:bilanpdf-tools")
include(":sdk:bilanpdf-viewer")
include(":sdk:bilanpdf-compose")
include(":sdk:bilanpdf-annotations")
include(":sdk:bilanpdf-signatures")
include(":sdk:bilanpdf-ocr")
include(":sdk:bilanpdf-java")
include(":sdk:bilanpdf-export")
include(":sdk:bilanpdf-native")
include(":sdk:bilanpdf-compat-androidpdfviewer")
