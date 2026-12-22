rootProject.name = "ReactModDetectorAddon"

include("common", "platform:bukkit")

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("libs.versions.toml"))
        }
    }
}
