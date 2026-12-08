package com.bitcoins.infrastructure

import com.redis.testcontainers.RedisContainer
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.containers.GenericContainer
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * Contêineres dos testes de integração, com as mesmas imagens do docker-compose (research.md R-11,
 * R-15). Como são beans, o Spring os inicia uma vez por contexto e os reaproveita entre classes.
 */
@TestConfiguration(proxyBeanMethods = false)
class ContainersConfiguration {
    @Bean
    @ServiceConnection
    fun postgres(): PostgreSQLContainer = PostgreSQLContainer(DockerImageName.parse("postgres:18.7"))

    @Bean
    @ServiceConnection
    fun redis(): RedisContainer = RedisContainer(DockerImageName.parse("redis:8.12.1"))

    @Bean
    @ServiceConnection
    fun kafka(): KafkaContainer = KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0"))

    @Bean
    fun mailpit(): MailpitContainer = MailpitContainer()

    @Bean
    fun mailpitProperties(mailpit: MailpitContainer): DynamicPropertyRegistrar =
        DynamicPropertyRegistrar { registry ->
            registry.add("spring.mail.host", mailpit::getHost)
            registry.add("spring.mail.port") { mailpit.getMappedPort(MailpitContainer.SMTP_PORT) }
        }
}

/** Mailpit: SMTP local e API HTTP para conferir os emails enviados. */
class MailpitContainer : GenericContainer<MailpitContainer>(DockerImageName.parse("axllent/mailpit:v1.34.1")) {
    init {
        addExposedPorts(SMTP_PORT, HTTP_PORT)
    }

    fun apiBaseUrl(): String = "http://$host:${getMappedPort(HTTP_PORT)}/api/v1"

    companion object {
        const val SMTP_PORT = 1025
        const val HTTP_PORT = 8025
    }
}
