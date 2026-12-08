package com.bitcoins.infrastructure

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

/** Base dos testes de integração dos adaptadores, com PostgreSQL, Redis, Kafka e Mailpit reais. */
@SpringBootTest(classes = [InfrastructureTestApplication::class])
@Import(ContainersConfiguration::class)
abstract class InfrastructureTestBase

/** Contexto mínimo dos testes de adaptadores: só as autoconfigurações, sem a composição do bootstrap. */
@SpringBootApplication
class InfrastructureTestApplication
