package com.bitcoins.domain.shared

import java.time.Instant

/**
 * Identificação de uma operação de escrita (depósito, compra, venda): o cliente, o identificador
 * e o instante, comuns a todos os lançamentos e ao evento de notificação da operação (FR-036).
 */
data class OperationStamp(
    val customerId: CustomerId,
    val operationId: OperationId,
    val occurredAt: Instant,
)
