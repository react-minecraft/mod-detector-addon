import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import com.g4vrk.moddetector.gradle.ExpandAddonDescriptor
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.SourceSetContainer

dependencies {
    compileOnly(project(":common"))
    compileOnly(libs.react.api)
    compileOnly(libs.react.common)
    compileOnly(libs.schedula.common)
    compileOnly(libs.jetbrains.annotations)
    compileOnly(libs.adventure.api)
    compileOnly(libs.slf4j)
    compileOnly(libs.configurate.yaml)
    compileOnly(libs.cloud.core)
    compileOnly(libs.netty)
    compileOnly(libs.packetevents) { isTransitive = false }
    compileOnly(libs.actions) { isTransitive = false }
    compileOnly(libs.paper.api) { isTransitive = false }
    compileOnly(libs.menu) { isTransitive = false }
}

configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

val commonResourceFiles = rootProject.fileTree("common/src/main/resources").matching {
    exclude("react-addon.yml")
}
val addonDescriptorProperties = mapOf(
    "version" to project.version.toString(),
    "description" to project.description.orEmpty(),
    "name" to "mod-detector-addon"
)

tasks.processResources {
    inputs.properties(addonDescriptorProperties)
    from(commonResourceFiles)
    filesMatching("react-addon.yml", ExpandAddonDescriptor(addonDescriptorProperties))
}

tasks.named<ShadowJar>("shadowJar") {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE

    val commonClasses = project(":common").extensions.getByType<SourceSetContainer>()
        .named("main")
        .map { it.output.classesDirs }
    from(commonClasses)
}

tasks.test {
    val addon = tasks.named<ShadowJar>("shadowJar").flatMap { it.archiveFile }
    inputs.file(addon)
    systemProperty("addon.jar", addon.get().asFile.absolutePath)
}
