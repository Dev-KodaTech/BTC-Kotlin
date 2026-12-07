package com.bitcoins.application.shared

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome

/**
 * Chaves de idempotência em memória para a operação [operation]. Uma chave gravada para outra
 * operação volta sem resultado, como no adaptador real, que só decodifica o próprio tipo.
 */
class InMemoryIdempotencyStore<R>(
    private val transactions: FakeTransactionRunner,
    private val operation: IdempotentOperation,
) : IdempotencyStore<R> {
    data class Stored(
        val request: IdempotentRequest,
        val operationId: OperationId,
        val result: Any?,
        val inTransaction: Boolean,
    )

    val stored = mutableMapOf<Pair<CustomerId, IdempotencyKey>, Stored>()
    var unavailable = false

    override fun find(
        customerId: CustomerId,
        key: IdempotencyKey,
    ): Outcome<IdempotentRecord<R>?, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        val record =
            stored[customerId to key]?.let {
                @Suppress("UNCHECKED_CAST")
                val result = if (it.request.operation == operation) it.result as R else null
                IdempotentRecord(it.request, result)
            }
        return Outcome.Success(record)
    }

    override fun record(
        customerId: CustomerId,
        key: IdempotencyKey,
        request: IdempotentRequest,
        operationId: OperationId,
        result: R,
    ): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        stored[customerId to key] = Stored(request, operationId, result, transactions.active)
        return Outcome.Success(Unit)
    }
}
