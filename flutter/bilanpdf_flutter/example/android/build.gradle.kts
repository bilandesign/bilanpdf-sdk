allprojects {
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android (OCR module) is published on JitPack.
        maven { url = uri("https://jitpack.io") }
        // BilanPDF SDK artifacts are published locally until Maven Central is ready.
        mavenLocal()
    }
}

val newBuildDir: Directory =
    rootProject.layout.buildDirectory
        .dir("../../build")
        .get()
rootProject.layout.buildDirectory.value(newBuildDir)

subprojects {
    val newSubprojectBuildDir: Directory = newBuildDir.dir(project.name)
    project.layout.buildDirectory.value(newSubprojectBuildDir)
}
subprojects {
    project.evaluationDependsOn(":app")
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
