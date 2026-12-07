package com.bitcoins.bootstrap

import com.bitcoins.infrastructure.ContainersConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource

/**
 * Base dos testes de contrato HTTP e de ponta a ponta: aplicação completa, com PostgreSQL, Redis,
 * Kafka e Mailpit em contêineres (research.md R-15).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ContainersConfiguration::class)
@TestPropertySource(
    properties = [
        "bitcoins.security.jwt-secret=$TEST_JWT_SECRET",
        // Tentativas de envio de email mais curtas que as de produção (1 s e 2 s).
        "bitcoins.notification.first-retry-delay=100ms",
        // Sem coleta e expurgo agendados: os testes os chamam diretamente, e a coleta consumiria as
        // respostas enfileiradas na fonte simulada.
        "bitcoins.quotation.history.collect-cron=-",
        "bitcoins.quotation.history.purge-cron=-",
    ],
)
abstract class IntegrationTestBase

/** 32 bytes fixos em Base64, somente para teste. */
const val TEST_JWT_SECRET = "dGVzdGUtdGVzdGUtdGVzdGUtdGVzdGUtdGVzdGUtMzI="
