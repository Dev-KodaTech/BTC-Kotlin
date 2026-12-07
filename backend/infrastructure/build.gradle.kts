// Adaptadores: persistência, cotação, identidade, notificação e agendamento.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.jpa)
    // JSON do evento de notificação (data-model.md seção 5).
    alias(libs.plugins.kotlin.serialization)
    // Contêineres de teste compartilhados com o bootstrap (imagens fixadas em um só lugar).
    `java-test-fixtures`
}

dependencies {
    implementation(platform(libs.spring.boot.bom))

    implementation(project(":application"))
    implementation(libs.shared)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.reflect)

    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.mail)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.oauth2.resource.server)
    implementation(libs.spring.boot.starter.restclient) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson")
    }
    implementation(libs.bouncycastle.bcprov)
    runtimeOnly(libs.postgresql)

    testFixturesImplementation(platform(libs.spring.boot.bom))
    testFixturesImplementation(libs.spring.boot.starter.test)
    testFixturesImplementation(libs.spring.boot.testcontainers)
    testFixturesImplementation(libs.testcontainers.postgresql)
    testFixturesImplementation(libs.testcontainers.kafka)
    testFixturesImplementation(libs.testcontainers.redis)

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.redis)
    testImplementation(libs.mockwebserver)
    testRuntimeOnly(libs.junit.platform.launcher)
}
