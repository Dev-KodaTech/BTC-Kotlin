// Borda HTTP: controllers, validação, mapeador único de erros e segurança. Não conhece a infrastructure.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(platform(libs.spring.boot.bom))

    implementation(project(":application"))
    implementation(libs.shared)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.reflect)

    // kotlinx.serialization é o único formato JSON (research.md R-07).
    implementation(libs.spring.boot.starter.webmvc) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson")
    }
    implementation(libs.spring.boot.starter.kotlinx.serialization.json)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.oauth2.resource.server)

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson")
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson-test")
    }
    testImplementation(libs.spring.boot.starter.security.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
