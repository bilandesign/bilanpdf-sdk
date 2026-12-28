import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.bundling.Jar
import org.gradle.plugins.signing.SigningExtension

/**
 * Publishes the release variant of an Android library with a complete POM,
 * a sources jar, and (when Dokka is applied) the HTML documentation packaged
 * as the javadoc artifact.
 *
 * Signing is enabled only when a PGP key is supplied through Gradle properties
 * or environment variables, so local builds stay usable without keys.
 */
plugins {
    `maven-publish`
}

/**
 * Final versions are effectively immutable once they reach Maven Central, so a
 * non-SNAPSHOT version can only be configured after an explicit approval
 * (`-PreleaseApproved=true`) and a full test run.
 */
val sdkVersion = providers.gradleProperty("bilanpdfVersion").getOrElse("0.1.0-SNAPSHOT")
val releaseApproved = providers.gradleProperty("releaseApproved")
    .map { it.toBoolean() }
    .getOrElse(false)
if (!sdkVersion.endsWith("-SNAPSHOT") && !releaseApproved) {
    throw GradleException(
        "Refusing to configure the final version '$sdkVersion': published releases " +
            "cannot be changed on Maven Central. Run the full test suite first, then " +
            "pass -PreleaseApproved=true, or keep a -SNAPSHOT version."
    )
}

extensions.configure<LibraryExtension> {
    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

val skipJavadoc = providers.gradleProperty("bilanpdfSkipJavadoc")
    .map { it.toBoolean() }
    .getOrElse(false)

val dokkaJavadocJar = if (!skipJavadoc && plugins.hasPlugin("org.jetbrains.dokka")) {
    tasks.register<Jar>("dokkaJavadocJar") {
        group = "documentation"
        description = "Packages the Dokka HTML output as the Maven javadoc artifact"
        dependsOn("dokkaGenerateHtml")
        archiveClassifier.set("javadoc")
        from(layout.buildDirectory.dir("dokka/html"))
    }
} else {
    null
}

afterEvaluate {
    extensions.configure<PublishingExtension> {
        repositories {
            if (providers.gradleProperty("centralBundle").map { it.toBoolean() }.getOrElse(false)) {
                // Maven layout for a Central Portal bundle; upload the zipped
                // directory after signing. Never publishes directly.
                maven {
                    name = "CentralBundle"
                    url = uri(rootProject.layout.buildDirectory.dir("central-bundle").get().asFile)
                }
            }

            val gprUser = providers.environmentVariable("GITHUB_ACTOR").orNull
                ?: providers.gradleProperty("gpr.user").orNull
            val gprKey = providers.environmentVariable("GITHUB_TOKEN").orNull
                ?: providers.gradleProperty("gpr.key").orNull
            if (gprUser != null && gprKey != null) {
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/bilandesign/bilanpdf-sdk")
                    credentials {
                        username = gprUser
                        password = gprKey
                    }
                }
            }
        }

        publications {
            create<MavenPublication>("release") {
                from(components["release"])

                groupId = "io.github.bilandesign"
                artifactId = project.name
                version = sdkVersion

                dokkaJavadocJar?.let { artifact(it) }

                pom {
                    name.set("BilanPDF ${project.name}")
                    description.set("BilanPDF SDK module: ${project.name}")
                    url.set("https://github.com/bilandesign/bilanpdf-sdk")
                    licenses {
                        license {
                            name.set("The Apache License, Version 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0")
                        }
                    }
                    developers {
                        developer {
                            id.set("bilandesign")
                            name.set("BilanDesign")
                        }
                    }
                    scm {
                        connection.set("scm:git:https://github.com/bilandesign/bilanpdf-sdk.git")
                        developerConnection.set("scm:git:ssh://git@github.com/bilandesign/bilanpdf-sdk.git")
                        url.set("https://github.com/bilandesign/bilanpdf-sdk")
                    }
                }
            }
        }
    }

    val signingKey = providers.gradleProperty("signingInMemoryKey").orNull
        ?: providers.environmentVariable("SIGNING_KEY").orNull
    if (signingKey != null) {
        pluginManager.apply("signing")
        extensions.configure<SigningExtension> {
            useInMemoryPgpKeys(
                providers.gradleProperty("signingInMemoryKeyId").orNull
                    ?: providers.environmentVariable("SIGNING_KEY_ID").orNull,
                signingKey,
                providers.gradleProperty("signingInMemoryKeyPassword").orNull
                    ?: providers.environmentVariable("SIGNING_PASSWORD").orNull
            )
            sign(extensions.getByType<PublishingExtension>().publications["release"])
        }
    }
}
