import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.dokka) apply false
    id("org.cyclonedx.bom") version "3.6.1"
}

val publishedSdkModules = listOf(
    "bilanpdf-annotations",
    "bilanpdf-compat-androidpdfviewer",
    "bilanpdf-compose",
    "bilanpdf-core",
    "bilanpdf-duplicates",
    "bilanpdf-engine-androidpdfrenderer",
    "bilanpdf-engine-pdfium",
    "bilanpdf-export",
    "bilanpdf-java",
    "bilanpdf-native",
    "bilanpdf-ocr",
    "bilanpdf-search",
    "bilanpdf-signatures",
    "bilanpdf-storage",
    "bilanpdf-tools",
    "bilanpdf-viewer",
)

// Modules that must stay consumable by apps on compileSdk 35/36/37.0.
// bilanpdf-compose is excluded because Compose UI 1.13.1 declares minCompileSdk 37.1.
val compatibilityModules = publishedSdkModules.filter { it != "bilanpdf-compose" }

// The AndroidPdfViewer replacement chain supports Android 5.0/API 21.
// Other SDK modules continue to require API 23.
val minSdk21Modules = setOf(
    "bilanpdf-core",
    "bilanpdf-engine-pdfium",
    "bilanpdf-viewer",
    "bilanpdf-compat-androidpdfviewer"
)

val verifyCompatAarMetadata = tasks.register("verifyCompatAarMetadata") {
    group = "verification"
    description = "Verifies that non-Compose SDK AARs do not require compileSdk above 35.0"
    dependsOn(compatibilityModules.map { ":sdk:$it:assembleDebug" })
    doLast {
        val problems = mutableListOf<String>()
        for (module in compatibilityModules) {
            val file = file(
                "sdk/$module/build/intermediates/aar_metadata/debug/" +
                    "writeDebugAarMetadata/aar-metadata.properties"
            )
            if (!file.isFile) {
                problems.add("$module: missing $file")
                continue
            }
            val properties = java.util.Properties()
            file.inputStream().use { properties.load(it) }
            val major = properties.getProperty("minCompileSdk")?.toIntOrNull()
            val minor = properties.getProperty("minCompileMinorSdk")?.toIntOrNull() ?: 0
            if (major == null) {
                problems.add("$module: missing minCompileSdk")
            } else if (major > 35 || (major == 35 && minor > 0)) {
                problems.add(
                    "$module: minCompileSdk=$major.$minor (expected <= 35.0)"
                )
            }
        }

        for (module in compatibilityModules) {
            val expectedMinSdk = if (module in minSdk21Modules) 21 else 23
            val manifest = file(
                "sdk/$module/build/intermediates/aapt_friendly_merged_manifests/debug/" +
                    "processDebugManifest/aapt/AndroidManifest.xml"
            )
            if (!manifest.isFile) {
                problems.add("$module: missing merged manifest $manifest")
                continue
            }
            val minSdk = Regex("""android:minSdkVersion="(\d+)"""")
                .find(manifest.readText())
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
            if (minSdk != expectedMinSdk) {
                problems.add("$module: minSdk=$minSdk (expected $expectedMinSdk)")
            }
        }

        if (problems.isNotEmpty()) {
            throw GradleException(
                "Compatibility metadata check failed:\n - " +
                    problems.joinToString("\n - ")
            )
        }
        logger.lifecycle(
            "Compatibility metadata check passed: " +
                "${compatibilityModules.size} modules require compileSdk <= 35.0; " +
                "${minSdk21Modules.size} legacy-chain modules require minSdk 21"
        )
    }
}

val generateReleasePoms = tasks.register("generateReleasePoms") {
    group = "publishing"
    description = "Generates the release POM of every published SDK module without publishing"
    dependsOn(publishedSdkModules.map { ":sdk:$it:generatePomFileForReleasePublication" })
}

val verifyReleasePoms = tasks.register("verifyReleasePoms") {
    group = "publishing"
    description = "Verifies release POM metadata (public SCM/URL, stdlib 2.2.0, no SNAPSHOT, versions)"
    val pomRoot = providers.gradleProperty("bilanpdfPomRoot").orNull
    val expectedVersion = providers.gradleProperty("bilanpdfVersion").orNull
    val projectRoot = layout.projectDirectory.asFile
    if (pomRoot == null) {
        dependsOn(generateReleasePoms)
    }
    outputs.upToDateWhen { false }

    doLast {
        val errors = mutableListOf<String>()
        val expectedRepoUrl = "https://github.com/bilandesign/bilanpdf-sdk"
        val expectedScmConnection = "scm:git:https://github.com/bilandesign/bilanpdf-sdk.git"
        val expectedScmDeveloperConnection = "scm:git:ssh://git@github.com/bilandesign/bilanpdf-sdk.git"

        val pomFiles = if (pomRoot == null) {
            publishedSdkModules.map { module ->
                val file = File(projectRoot, "sdk/$module/build/publications/release/pom-default.xml")
                if (!file.isFile) {
                    errors.add(
                        "Missing generated POM for $module: ${file.relativeTo(projectRoot).path} " +
                            "(run generateReleasePoms first)"
                    )
                }
                file
            }.filter { it.isFile }
        } else {
            val root = File(pomRoot).let { if (it.isAbsolute) it else File(projectRoot, pomRoot) }
            if (!root.isDirectory) {
                throw GradleException("POM verification root does not exist: $root")
            }
            root.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".pom") }
                .toList()
        }

        if (pomFiles.size != publishedSdkModules.size) {
            errors.add(
                "Expected ${publishedSdkModules.size} release POM files, found ${pomFiles.size}"
            )
        }
        if (expectedVersion != null && expectedVersion.contains("SNAPSHOT")) {
            errors.add("Expected release version must not be a SNAPSHOT: '$expectedVersion'")
        }

        fun Element.directChild(tag: String): Element? {
            val nodes = childNodes
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element && node.tagName == tag) return node
            }
            return null
        }

        fun Element.directText(tag: String): String =
            directChild(tag)?.textContent?.trim().orEmpty()

        var releaseVersion: String? = expectedVersion
        val seenArtifacts = mutableSetOf<String>()
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false

        for (file in pomFiles) {
            val path = file.relativeTo(projectRoot).path
            fun fail(message: String) {
                errors.add("$path: $message")
            }

            val raw = file.readText()
            if (raw.contains("SNAPSHOT")) {
                fail("contains a SNAPSHOT version")
            }

            val project = try {
                factory.newDocumentBuilder().parse(file).documentElement
            } catch (e: Exception) {
                fail("not valid XML: ${e.message}")
                continue
            }
            if (project.tagName != "project") {
                fail("unexpected root element '${project.tagName}'")
                continue
            }

            val groupId = project.directText("groupId")
            val artifactId = project.directText("artifactId")
            val version = project.directText("version")
            if (groupId != "io.github.bilandesign") {
                fail("groupId must be io.github.bilandesign but was '$groupId'")
            }
            if (artifactId !in publishedSdkModules) {
                fail("unexpected artifactId '$artifactId'")
            } else if (!seenArtifacts.add(artifactId)) {
                fail("duplicate artifactId '$artifactId'")
            }
            if (version.isBlank()) {
                fail("missing version")
            } else {
                if (releaseVersion == null) releaseVersion = version
                if (version != releaseVersion) {
                    fail("version '$version' does not match expected '$releaseVersion'")
                }
            }
            if (project.directText("packaging") != "aar") {
                fail("packaging must be aar but was '${project.directText("packaging")}'")
            }
            if (project.directText("name") != "BilanPDF $artifactId") {
                fail("unexpected name '${project.directText("name")}'")
            }
            if (project.directText("description") != "BilanPDF SDK module: $artifactId") {
                fail("unexpected description '${project.directText("description")}'")
            }
            if (project.directText("url") != expectedRepoUrl) {
                fail("url must be $expectedRepoUrl but was '${project.directText("url")}'")
            }

            val license = project.directChild("licenses")?.let { licenses ->
                val nodes = licenses.getElementsByTagName("license")
                if (nodes.length == 1) nodes.item(0) as? Element else null
            }
            if (license == null) {
                fail("missing licenses/license")
            } else {
                if (license.directText("name") != "The Apache License, Version 2.0") {
                    fail("unexpected license name '${license.directText("name")}'")
                }
                if (license.directText("url") != "https://www.apache.org/licenses/LICENSE-2.0") {
                    fail("unexpected license url '${license.directText("url")}'")
                }
            }

            val developer = project.directChild("developers")?.let { developers ->
                val nodes = developers.getElementsByTagName("developer")
                if (nodes.length == 1) nodes.item(0) as? Element else null
            }
            if (developer == null) {
                fail("missing developers/developer")
            } else {
                if (developer.directText("id") != "bilandesign") {
                    fail("unexpected developer id '${developer.directText("id")}'")
                }
                if (developer.directText("name").isBlank()) {
                    fail("developer name is empty")
                }
            }

            val scm = project.directChild("scm")
            if (scm == null) {
                fail("missing scm")
            } else {
                if (scm.directText("url") != expectedRepoUrl) {
                    fail("scm.url must be $expectedRepoUrl but was '${scm.directText("url")}'")
                }
                if (scm.directText("connection") != expectedScmConnection) {
                    fail("scm.connection must be $expectedScmConnection")
                }
                if (scm.directText("developerConnection") != expectedScmDeveloperConnection) {
                    fail("scm.developerConnection must be $expectedScmDeveloperConnection")
                }
            }

            var hasStdlib = false
            val dependencies = project.directChild("dependencies")
            if (dependencies != null) {
                val nodes = dependencies.getElementsByTagName("dependency")
                for (i in 0 until nodes.length) {
                    val dependency = nodes.item(i) as? Element ?: continue
                    val depGroup = dependency.directText("groupId")
                    val depArtifact = dependency.directText("artifactId")
                    val depVersion = dependency.directText("version")
                    if (depVersion.contains("SNAPSHOT") || depArtifact.contains("SNAPSHOT")) {
                        fail("dependency $depGroup:$depArtifact uses a SNAPSHOT version")
                    }
                    if (depGroup == "org.jetbrains.kotlin" && depArtifact == "kotlin-stdlib") {
                        hasStdlib = true
                        if (depVersion != "2.2.0") {
                            fail("kotlin-stdlib must be 2.2.0 but was '$depVersion'")
                        }
                    }
                    if (depGroup == "io.github.bilandesign") {
                        if (depArtifact !in publishedSdkModules) {
                            fail("internal dependency has unexpected artifactId '$depArtifact'")
                        }
                        if (depVersion != version) {
                            fail(
                                "internal dependency $depArtifact has version '$depVersion', " +
                                    "expected '$version'"
                            )
                        }
                    }
                }
            }
            if (!hasStdlib) {
                fail("missing org.jetbrains.kotlin:kotlin-stdlib dependency")
            }
        }

        val expectedArtifacts = publishedSdkModules.toSet()
        val missingArtifacts = expectedArtifacts - seenArtifacts
        if (missingArtifacts.isNotEmpty()) {
            errors.add("Missing release POM(s) for: ${missingArtifacts.sorted().joinToString(", ")}")
        }

        if (errors.isNotEmpty()) {
            throw GradleException(
                "POM verification failed (${errors.size} error(s)):\n - " +
                    errors.joinToString("\n - ")
            )
        }
        logger.lifecycle(
            "POM verification passed: ${pomFiles.size} modules, version ${releaseVersion ?: "(none)"}, " +
                "public SCM/URL, kotlin-stdlib 2.2.0, no SNAPSHOT"
        )
    }
}
