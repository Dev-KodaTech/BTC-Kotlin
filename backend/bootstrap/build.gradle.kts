// Composição: único módulo que conhece todos os outros; @SpringBootApplication e configuração.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
}

dependencies {
    implementation(platform(libs.spring.boot.bom))

    implementation(project(":domain"))
    implementation(project(":application"))
    implementation(project(":infrastructure"))
    implementation(project(":api"))
    implementation(libs.shared)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.reflect)
    implementation(libs.spring.tx)

    implementation(libs.spring.boot.starter.webmvc) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson")
    }
    implementation(libs.spring.boot.starter.kotlinx.serialization.json)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.oauth2.resource.server)
    // Composição dos adaptadores: EntityManagerFactory, @EntityScan e StringRedisTemplate.
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.data.redis)
    // Composição da notificação: KafkaTemplate, tópico e JavaMailSender.
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.mail)

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test) {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson")
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-jackson-test")
    }
    testImplementation(testFixtures(project(":infrastructure")))
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.redis)
    // Fonte de cotação simulada nos testes de contrato (research.md R-15).
    testImplementation(libs.mockwebserver)
    testRuntimeOnly(libs.junit.platform.launcher)
}
