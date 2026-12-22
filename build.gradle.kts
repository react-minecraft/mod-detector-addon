import com.diffplug.gradle.spotless.SpotlessExtension
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.attributes.java.TargetJvmVersion
import util.VersionUtility

plugins {
    id("java-library")
    alias(libs.plugins.shadow)
}

version = VersionUtility.version(project, version.toString())

subprojects {

    apply(plugin = "java-library")
    apply(plugin = "com.gradleup.shadow")
    apply(plugin = "com.diffplug.spotless")

    extensions.configure<SpotlessExtension> {

        lineEndings = com.diffplug.spotless.LineEnding.UNIX

        java {

            endWithNewline()
            leadingTabsToSpaces(4)

            removeUnusedImports()

            trimTrailingWhitespace()
            targetExclude("build/generated/**/*")

        }

    }

    group = rootProject.group
    version = rootProject.version
    description = rootProject.description

    repositories {

        mavenCentral()
        maven("https://repo.codemc.io/repository/maven-public/") {
            content { includeGroup("com.github.retrooper") }
        }

        maven {

            url = uri("https://repo.papermc.io/repository/maven-public/")
            content { includeGroup("com.destroystokyo.paper") }

        }

        maven {

            url = uri("https://jitpack.io/")

        }

    }

    plugins.withType<JavaPlugin> {

        configurations.configureEach {
            if (name == "testRuntimeClasspath") {
                attributes.attribute(
                    TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
                    JavaVersion.current().majorVersion.toInt()
                )
            } else if (name == "compileClasspath" || name.endsWith("CompileClasspath")) {
                attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 17)
            }
        }

        dependencies {
            "testImplementation"(
                platform(rootProject.libs.junit.bom)
            )

            "testImplementation"(
                rootProject.libs.junit.jupiter
            )

            "testRuntimeOnly"(
                rootProject.libs.junit.platform.launcher
            )
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }

    extensions.configure<JavaPluginExtension> {

        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17

        withSourcesJar()

    }

    tasks {

        withType<JavaCompile>().configureEach {

            options.encoding = "UTF-8"
            options.release.set(17)

        }

        withType<ShadowJar>().configureEach {

            archiveFileName = "mod-detector-addon-${project.name}-${project.version}.jar"
            archiveClassifier = ""

            duplicatesStrategy = DuplicatesStrategy.EXCLUDE

            mergeServiceFiles()

        }

        named("build") {

            dependsOn(named("shadowJar"))

        }

    }

}

tasks {

    clean {

        dependsOn(subprojects.map { "${it.path}:clean" })

    }

    build {

        dependsOn(subprojects.map { "${it.path}:build" })

    }

}

defaultTasks("clean", "build")
