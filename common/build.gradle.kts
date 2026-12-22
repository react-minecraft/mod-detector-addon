dependencies {
    compileOnly(libs.react.api)
    compileOnly(libs.jetbrains.annotations)
    compileOnly(libs.configurate.yaml)
    compileOnly(libs.netty)
}

configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}
