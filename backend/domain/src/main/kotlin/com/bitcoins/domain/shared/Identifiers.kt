package com.bitcoins.domain.shared

import java.util.UUID

// Classes de dados, e não value classes, para que o tipo apareça na assinatura JVM (o resolvedor
// de argumentos do Spring MVC e o mapeamento JPA enxergam `CustomerId`, não `UUID`).

/** Identificador do cliente; vem sempre do `sub` do JWT (FR-009). */
data class CustomerId(
    val value: UUID,
) {
    override fun toString(): String = value.toString()

    companion object {
        fun random(): CustomerId = CustomerId(UUID.randomUUID())
    }
}

data class InvestmentId(
    val value: UUID,
) {
    override fun toString(): String = value.toString()

    companion object {
        fun random(): InvestmentId = InvestmentId(UUID.randomUUID())
    }
}

/** Identificador de uma operação de escrita (depósito, compra, venda), comum a lançamentos e evento. */
data class OperationId(
    val value: UUID,
) {
    override fun toString(): String = value.toString()

    companion object {
        fun random(): OperationId = OperationId(UUID.randomUUID())
    }
}
