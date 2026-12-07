// Aplicação: casos de uso e portas, sem framework. Depende apenas do domínio.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domain"))

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
